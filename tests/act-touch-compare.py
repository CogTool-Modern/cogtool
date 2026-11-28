#!/usr/bin/env python3
"""Compare real motor requests in local ACT-R 7 and CogTool's ACT-R 6 image."""
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parent.parent
SOURCE = Path(os.environ.get('ACTR7_SOURCE', '/Applications/actr7.x'))
SBCL = os.environ.get('SBCL', 'sbcl')
CLISP = os.environ.get('COGTOOL_CLISP', str(ROOT / 'clisp-mac-arm64/lisp.run'))
IMAGE = os.environ.get('COGTOOL_ACTR_IMAGE', str(ROOT / 'clisp-mac-arm64/actr6.mem'))

# Each pair issues equivalent requests in the same order. Release must follow
# hold; later cases exercise parameters that change the underlying Fitts time.
CASES = [
    ('tap', 'tap', 'ct-tap', 'hand right finger index'),
    ('hold', 'tap-hold', 'ct-hold', 'hand right finger index'),
    ('release', 'tap-release', 'ct-release', 'hand right finger index'),
    ('swipe-slow', 'swipe', 'ct-swipe', 'hand right finger index r 500 theta 0 num-fngrs 2 swipe-speed 1'),
    ('swipe-fast', 'swipe', 'ct-swipe', 'hand right finger index r 500 theta 0 num-fngrs 2 swipe-speed 5'),
    ('pinch-in', 'pinch', 'ct-pinch', 'hand right finger index start-width 100 end-width 20'),
    ('pinch-out', 'pinch', 'ct-pinch', 'hand right finger index start-width 20 end-width 500'),
    ('rotate-45', 'rotate', 'ct-rotate', 'hand right finger index rotation 0.785'),
    ('rotate-minus-90', 'rotate', 'ct-rotate', 'hand right finger index rotation -1.57'),
    # ACT-Touch also has an index-thumb gesture; CogTool has no equivalent.
    ('index-thumb', 'index-thumb', None, 'hand right finger index r 100 theta 0'),
]

HOOK = r'''
(defmethod compute-prep-time :around ((motor motor-module) (movement movement-style))
  (let ((prep (call-next-method)))
    (format t "~%CT-PREP ~a ~,8f~%" (style-name movement) prep)
    prep))
(defmethod compute-finish-time :around ((motor motor-module) (movement movement-style))
  (let ((finish (call-next-method)))
    (format t "~%CT-RESULT ~a ~,8f ~,8f~%" (style-name movement)
            (exec-time movement) finish)
    finish))
'''


def model(modern):
    productions = []
    cases = CASES if modern else [case for case in CASES if case[2]]
    for i, (_, reference, cogtool, params) in enumerate(cases):
        command = reference if modern else cogtool
        if not modern:
            params = re.sub(r'\b(start-width|end-width|rotation)\b', r'ct-\1', params)
        request = ('cmd ' if modern else 'isa ') + command + ' ' + params
        productions.append(f'''(p case-{i} =goal> isa probe-goal state s{i}
  ?manual> state free ==> =goal> state s{i+1} +manual> {request})''')
    return '''(clear-all)
(define-model touch-compare
 (sgp :v nil :randomize-time nil)
 (chunk-type probe-goal state)
 (add-dm (probe-start isa probe-goal state s0))
 (goal-focus probe-start)
 %s)
''' % '\n'.join(productions)


def run(command, cwd, label):
    result = subprocess.run(command, cwd=cwd, text=True, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT)
    if result.returncode:
        raise RuntimeError(f'{label} exited {result.returncode}:\n{result.stdout}')
    matches = re.findall(r'^CT-RESULT\s+(\S+)\s+([\d.]+)\s+([\d.]+)\s*$',
                         result.stdout, re.MULTILINE)
    cases = CASES if label == 'ACT-R 7' else [case for case in CASES if case[2]]
    if len(matches) != len(cases):
        raise RuntimeError(f'{label} produced {len(matches)} of {len(cases)} results:\n{result.stdout}')
    expected = [c[1 if label == 'ACT-R 7' else 2].upper() for c in cases]
    if [m[0].lstrip(':').upper() for m in matches] != expected:
        raise RuntimeError(f'{label} returned unexpected movement order: {matches}')
    preps = re.findall(r'^CT-PREP\s+(\S+)\s+([\d.]+)\s*$', result.stdout, re.MULTILINE)
    if [m[0].lstrip(':').upper() for m in preps] != expected:
        raise RuntimeError(f'{label} returned unexpected preparations: {preps}\n{result.stdout}')
    signal = re.findall(r'^CT-SIGNALS (\d+)\s*$', result.stdout, re.MULTILINE)
    if signal != [str(len(cases))]:
        raise RuntimeError(f'{label} received unexpected device callbacks: {signal}\n{result.stdout}')
    return [(float(p[1]), float(m[1]), float(m[2])) for p, m in zip(preps, matches)]


def main():
    if not (SOURCE / 'extras/act-touch/act-touch.lisp').is_file():
        raise RuntimeError(f'ACT-Touch not found under {SOURCE}; set ACTR7_SOURCE')
    with tempfile.TemporaryDirectory(prefix='cogtool-touch-compare-') as tmp:
        tmp = Path(tmp)
        # ACT-R may write compiled files on load; keep the installation untouched.
        actr = tmp / 'actr'
        shutil.copytree(SOURCE, actr)
        modern = tmp / 'modern.lisp'
        modern.write_text('''(require-extra "act-touch")
(defvar *compare-signals* 0)
(defun compare-signal (&rest args) (declare (ignore args)) (incf *compare-signals*))
(add-act-r-command "compare-signal" 'compare-signal "Record touch callbacks")
''' + HOOK + model(True) + '''
(start-hand-at-touch)
(dolist (name '("touch-tap" "touch-tap-hold" "touch-tap-release" "touch-swipe" "touch-pinch" "touch-rotate" "touch-index-thumb"))
  (monitor-act-r-command name "compare-signal"))
(run 30)
(format t "~%CT-SIGNALS ~d~%" *compare-signals*)
''', encoding='utf-8')
        cogtool = tmp / 'cogtool.lisp'
        cogtool.write_text('''(load "java/edu/cmu/cs/hcii/cogtool/resources/cogtool-act-touch-timing.lisp")
(defvar *cogtool-plist* nil)
(defun emit-trace (&rest args) (declare (ignore args)))
(defmacro def-additional-params (&rest args) (declare (ignore args)) nil)
(load "java/edu/cmu/cs/hcii/cogtool/resources/cogtool-act-touch-motor.lisp")
(defclass ct-probe-device () ())
(defmethod get-mouse-coordinates ((device ct-probe-device)) #(0 0))
(defvar *compare-signals* 0)
(defun transition (&rest args) (declare (ignore args)) (incf *compare-signals*))
''' + HOOK + model(False) + '''(install-device (make-instance 'ct-probe-device))
(cogtouch-reset)
(run 30)
(format t "~%CT-SIGNALS ~d~%" *compare-signals*)
''', encoding='utf-8')
        reference = run([SBCL, '--noinform', '--non-interactive', '--load',
                         'load-single-threaded-act-r.lisp', '--load', str(modern)], actr, 'ACT-R 7')
        actual = run([CLISP, '-M', IMAGE, '-q', '-norc', '-on-error', 'exit',
                      '-i', str(cogtool)], ROOT, 'CogTool')
    print('Times in seconds: preparation, execution after preparation, and motor finish after preparation.')
    print(f'{"case":<18} {"R7 prep":>8} {"CT prep":>8} {"R7 exec":>8} {"CT exec":>8} {"R7 finish":>10} {"CT finish":>10} {"max diff":>10}')
    failed = False
    for case, ref, got in zip(CASES, reference, actual):
        diff = max(abs(a-b) for a, b in zip(ref, got))
        failed |= diff > 0.002
        print(f'{case[0]:<18} {ref[0]:8.4f} {got[0]:8.4f} {ref[1]:8.4f} {got[1]:8.4f} {ref[2]:10.4f} {got[2]:10.4f} {diff:10.4f}')
    extra = reference[-1]
    print(f'{CASES[-1][0]:<18} {extra[0]:8.4f} {"n/a":>8} {extra[1]:8.4f} {"n/a":>8} {extra[2]:10.4f} {"n/a":>10} {"n/a":>10}')
    if failed:
        sys.stdout.flush()
        raise RuntimeError('Timings differ by more than 2 ms')
    print('PASS: all preparation, execution and finish times agree within 2 ms.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, RuntimeError) as exc:
        print(f'ERROR: {exc}', file=sys.stderr)
        sys.exit(1)
