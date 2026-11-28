# ACT-Touch compatibility investigation

CogTool can predict ACT-Touch gesture demonstrations through an ACT-R 6
compatibility implementation. The probes described below verify separate
compatibility and timing pieces; `TouchPredictionSmoke.java` also exercises
generated CogTool models and the prediction pipeline. See
[ACT-Touch prediction details](../docs/help/act-touch-prediction.md) for the model
assumptions and current restrictions.

## Source and runtime

`fixtures/act-touch-r13.lisp` is the unmodified revision 13 of ACT-Touch,
retrieved from [commit cbe31a3443efd24e0627f59a10c0a60e54eebb4a](https://github.com/tamborello/ACT-Touch/blob/cbe31a3443efd24e0627f59a10c0a60e54eebb4a/act-touch.lisp).
Its source header identifies its author, copyright, and LGPL license. Revision
13 targets ACT-R 6.1. This is an older implementation than the ACT-R 7.12+
version distributed in `extras/act-touch` with current ACT-R.

CogTool bundles an older ACT-R 6 image. It includes `defstyle`,
`extend-manual-requests`, and style scheduling, but lacks the
`handle-style-request` function expected by revision 13. Loading the original
file without an adapter therefore prints six warnings and does not register
the associated requests, even though Lisp reports that the file loaded.

## Running the probe

On Apple Silicon macOS, from the repository root:

```sh
sh tests/act-touch-compat-probe.sh
```

The script defaults to `clisp-mac-arm64/lisp.run` and its `actr6.mem` image.
To use another compatible CLISP executable and CogTool ACT-R image, set
`COGTOOL_CLISP` and `COGTOOL_ACTR_IMAGE` to their paths. The executable must
be able to load the selected image.

The probe loads `act-touch-compat-adapter.lisp` first, then the unmodified
revision 13 fixture. It runs a model with a synthetic device and checks that
callbacks arrive in order for tap, tap-hold, tap-release, a two-finger swipe,
a pinch, and a rotate. It also checks selected callback parameters. A successful
run prints a `RESULT` list and exits with status zero. Revision 13 redefines
the existing `AIF` macro, so CLISP emits a redefinition warning.

## Modern timing calculations in ACT-R 6

`java/edu/cmu/cs/hcii/cogtool/resources/cogtool-act-touch-timing.lisp` contains
a preliminary port of the modern module's tap, release, swipe, pinch, and
rotation timing calculations. Run `sh tests/act-touch-timing-probe.sh` to
exercise them with CogTool's bundled ACT-R image. For the two rotations in the
ACT-R 7 reference demo, its calculated finish times agree within 2 ms with
the demo's trace after preparation, with timing noise disabled and
matching motor defaults. The probe also checks that swipe speed, pinch width,
and rotation angle affect timing in the expected directions. Timing after
preparation is only part of a task prediction.

Generated gesture models load the helpers and `cogtool-act-touch-motor.lisp`,
which adds motor requests, virtual touch-hand positions and contacts, and
scheduled frame transitions. This is a compatibility implementation of the
selected modern timing behavior, not a load of the modern ACT-R 7 module.
The end-to-end smoke test exercises the pipeline, but the timing comparisons
above are not empirical validation of complete human task predictions.

## Comparing gesture operators with an installed ACT-R 7

Run the comparison from the repository root:

```sh
python3 tests/act-touch-compare.py
```

It requires Python 3, SBCL, an ACT-R 7 installation with `extras/act-touch`,
and a compatible CogTool CLISP executable and ACT-R 6 image. It defaults to
`/Applications/actr7.x`, `sbcl`, and the bundled Apple Silicon CLISP and
image. Set `ACTR7_SOURCE`, `SBCL`, `COGTOOL_CLISP`, or `COGTOOL_ACTR_IMAGE`
to override those paths. The ACT-R 7 installation is copied to a temporary
directory so that loading it does not write compiled files to the installation.

The test runs the same sequence of actual motor requests in each runtime with
random timing disabled and the default touch and motor parameters. It checks
that every request produced a device callback. It reports preparation,
execution, and finish durations in seconds; execution and finish are measured
from the end of preparation. Add preparation and finish to obtain the motor
operator duration through completion. These are consecutive requests, so the
preparation of an operator can depend on the preceding operator. Execution is
when the gesture output is delivered; the motor can remain busy afterward.
The sequence uses the right index finger, and includes:

| Case | Parameters |
| --- | --- |
| Tap, hold, release | Release follows hold on the same finger |
| Swipe slow, fast | Two fingers, 500 px, direction 0, speeds 1 and 5 |
| Pinch in, out | 100 to 20 px, then 20 to 500 px |
| Rotate | 0.785, then -1.57 radians |
| Index-thumb | 100 px at direction 0; ACT-R 7 only |

The separate index-thumb movement is not implemented as a CogTool gesture,
so the table reports its ACT-R 7 timing without a comparison. A drag is a
hold, a `move-hand-touch`, and a release; the timing of the hand movement,
hand-to-touch, visual targeting, and complete CogTool predictions are outside
this gesture-operator comparison. Those depend on positions, target geometry,
contact state, and additional settings. The test does not claim to validate
human movement times, all parameter combinations, or other ACT-R versions.

The test exits nonzero if a callback is missing or any corresponding timing
differs by more than 2 ms. With the local ACT-R 7 installation used for this
investigation, execution and finish agree within 0.1 ms, but the test currently
**fails** on preparation: the second swipe takes 50 ms more in CogTool, while
the second rotation takes 50 ms less. ACT-Touch inherits ACT-R's
`hfrt-movement` feature comparison, whereas CogTool compares its gesture
parameter slots; changing swipe speed or rotation consequently has different
preparation costs. The comparison makes these differences visible rather than
asserting that the implementations are identical.

## What the probe does and does not establish

The adapter translates the six explicit manual requests tested here into the
older motor module's style methods. This proves that those requests can be
registered and that their methods and synthetic callbacks execute. The adapter
is intentionally scoped to the test; it does not validate all feature types,
maintain finger contact state, or implement CogTool's device behavior. With
randomization disabled, the probe checks that revision 13 motor execution time
increases with swipe distance and pinch width change, but remains unchanged when
the rotation angle changes. These are not complete CogTool task predictions.
The probe does not exercise move-hand-touch or test save/load, demonstrations,
transitions, or the GUI.

To run the installed modern ACT-R 7 ACT-Touch reference demo separately, use
`sh tests/act-touch-modern-reference.sh`. It requires SBCL and Python 3, copies
`/Applications/actr7.x` into a temporary directory, and runs the demo with a
touch device. Override the source with `ACTR7_SOURCE` or the SBCL executable
with `SBCL`. The test checks that the larger right-hand rotation takes longer
after preparation than the smaller one. These reference timings are not CogTool
task predictions, and are not directly comparable to revision 13 timings
because the runtime and motor calculations differ.

The revision 13 request handler for move-hand-touch expects a newer
`verify-single-explicit-value` signature than CogTool's bundled version.
The production adapter uses the older API and its own touch-hand state. Revision
13's timing is not interchangeable with modern ACT-Touch: the latter adds
configurable swipe speed and different gesture calculations. The integrated
implementation has deliberate limits described in the prediction details.

## El Batran and Dunlop's touch KLM measurements

El Batran and Dunlop, *Enhancing KLM (Keystroke-Level Model) to Fit Touch
Screen Mobile Devices*, MobileHCI 2014, DOI
[10.1145/2628363.2628385](https://doi.org/10.1145/2628363.2628385), report
approximate movement times for specific scenarios (table 1):

| Scenario | Approximate movement time |
| --- | ---: |
| Untargeted swipe over half the width of a 5-inch screen | 70 ms |
| Zoom a 100 x 100 px image to 350 x 350 px | 200 ms |
| Point from home to a 200 x 200 px icon at distance 700 px | 80 ms |

These scenarios can inform example gesture configurations and offer reference
observations for validation. The zoom dimensions describe the image, not the
starting or ending separation of the user's fingers; the swipe length in
pixels also depends on the display's physical dimensions and pixel density.
The paper does not specify defaults for ACT-Touch's hand, finger count, swipe
speed, pinch separation, or rotation angle.

The paper also reports fitted movement-time equations in milliseconds using
the Shannon index of difficulty `ID = log2(D/W + 1)`. Using the authors' fit
for IDs 1 through 3, the equations are 44.78 + 34.64 ID for swipe,
54.38 + 13.27 ID for tap, and 13.75 + 94.33 ID for zoom. The paper also gives
different fits including ID 4 and reports poor fit at that level for swipe
and zoom. Its tests used an iPad Mini; the swipe and zoom studies involved 30
participants and the tap study 21.

These fitted KLM equations are distinct from ACT-Touch's movement and timing
model. In particular, the fitted slope must not be substituted for CogTool's
ACT-R peck Fitts coefficient without defining and validating a different
prediction model. Research settings for these values should be connected to
an implemented model before they are offered as adjustable parameters.
