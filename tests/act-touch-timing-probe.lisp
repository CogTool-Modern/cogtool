;;; Exercise the ACT-Touch timing port in the bundled ACT-R 6 image.
(load "java/edu/cmu/cs/hcii/cogtool/resources/cogtool-act-touch-timing.lisp")
(clear-all)
(define-model touch-timing-probe (sgp :v nil :randomize-time nil))
(let* ((motor (get-module :motor))
       (short (cogtouch-rotate-move-time motor 0.785 120 5))
       (long (cogtouch-rotate-move-time motor 1.57 120 5))
       (negative (cogtouch-rotate-move-time motor -1.57 120 5))
       (slow (cogtouch-swipe-move-time motor 1000 1 500))
       (fast (cogtouch-swipe-move-time motor 1000 5 500))
       (small (cogtouch-pinch-move-time motor 20 50 72 1))
       (large (cogtouch-pinch-move-time motor 20 500 72 1))
       (exec (cogtouch-movement-exec-time motor long))
       (finish (cogtouch-movement-finish-time motor exec long)))
  (assert (> long short))
  (assert (= long negative))
  (assert (> slow fast))
  (assert (> large small))
  (assert (> finish exec))
  ;; The ACT-R 7 demo, with the same motor defaults and randomness disabled,
  ;; finishes these rotations 0.587 and 0.731 seconds after preparation.
  ;; Round-off in its millisecond trace accounts for the tolerance.
  (assert (< (abs (- (cogtouch-movement-finish-time
                       motor (cogtouch-movement-exec-time motor short) short)
                     0.587)) 0.002))
  (assert (< (abs (- finish 0.731)) 0.002))
  (assert (= (cogtouch-release-exec-time motor)
             (+ (init-time motor) (burst-time motor))))
  (assert (> (cogtouch-tap-exec-time motor 72 1 (peck-fitts-coeff motor)) 0))
  (format t "ACT-Touch timing probe passed: rotate ~,4F/~,4F, swipe ~,4F/~,4F, pinch ~,4F/~,4F seconds~%"
          short long slow fast small large))
