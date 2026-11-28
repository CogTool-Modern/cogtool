---
title: ACT-Touch Gesture Prediction
layout: app_help
---

# ACT-Touch gesture prediction

CogTool predicts demonstrations containing ACT-Touch taps, holds, releases,
swipes, pinches/spreads, and rotations. A gesture's transition is delivered at
the gesture's motor execution event, not when the hand moves to the widget.
The prediction includes CogTool's cognitive and visual operations and ACT-R's
motor preparation, initiation, execution, and finish times. The timeline
identifies the hand used for each touch action.

The bundled prediction engine is ACT-R 6. The ACT-R 7 ACT-Touch module cannot
be loaded directly into that engine. CogTool instead implements compatible
motor requests and touch-hand state and ports the modern ACT-Touch timing
calculations. It does not load the ACT-R 7 module inside CogTool. The ACT-R 6
revision 13 fixture in `tests` is used for compatibility investigation and is
not the production module.

## Demonstrations and contact state

Select **Touch gesture** on a touchscreen transition and configure its hand,
finger, and gesture-specific values. A hold leaves that finger down; release
must use the same hand and finger after the hold. A tap or another gesture
cannot use an already held finger, including a thumb needed by pinch or
rotation. A swipe uses the selected finger and the subsequent fingers in the
order index, middle, ring, pinkie, thumb. These constraints are checked before
prediction.

Each hand has a virtual touchscreen position. The model starts the left index
finger at (0, 300) pixels and the right index finger at (1024, 300), matching
the modern ACT-Touch defaults. Other fingers use its standard offsets. Before a
gesture other than release, CogTool moves the selected finger to the center of
the source widget, translating the whole hand. Release occurs at the held
finger's existing position. Movement to an unchanged position takes no motor
movement. Finger positions are deterministic; the touch-specific positional
noise and drag-delay options of modern ACT-Touch are not modeled.

Touch hands are currently tracked separately from CogTool's keyboard, mouse,
and legacy stylus/tap hands. Therefore a demonstration that contains a new
ACT-Touch gesture **and** a keyboard, mouse, or legacy touch action is rejected
for prediction rather than omitting hand-switching costs. Auto-generated legacy
menu actions have the same restriction. An older saved gesture script can also
contain an automatically generated mouse-home step; regenerate that script
from its demonstration before recomputing it. Speech and cognitive steps can
still be used with gesture demonstrations. HTML prototype export does not
implement these new gestures.

## Research parameters

Enable **Research Commands**, then **Use alternative ACT-R parameters**, to
change the following global defaults alongside the existing Fitts settings.
Otherwise CogTool uses the default values below. A swipe with an explicit speed
uses that speed; **Model default** uses the global speed.

| Setting | Default | Unit |
| --- | ---: | --- |
| Swipe speed | 3 | 1–5 |
| Swipe target width | 500 | pixels |
| Touch display density | 72 | pixels per inch |
| Finger height | 1.00 | inches |
| Thumb width | 1.00 | inches |
| Finger spacing | 0.75 | inches |
| Rotation tolerance | 5.00 | degrees |

These are ACT-Touch model defaults, not calibrated values taken from El Batran
and Dunlop's paper. Display density is applied to the model's ACT-R display
interface when touch gestures are present; it affects conversions between
pixels and visual angle. Peck Fitts coefficient and motor initiation time use
the existing ACT-R research settings. These parameters are global preferences,
not values stored in a project. Recompute predictions after changing them.

## Timing and validation

The ACT-R motor Fitts calculation is `max(minimum, b * log2(distance / width +
0.5))`. Tap uses the finger-height distance converted to visual angle and the
peck coefficient. Release takes motor initiation plus a burst. Swipe uses
coefficient `1 / speed²`, the configured swipe target width, and the configured
distance. Pinch uses the change in finger separation and the thumb width.
Rotation uses arc distance `0.5 * diameter * abs(angle)` and a target arc
corresponding to the configured angular tolerance. Pinch, rotation, and swipe
include the outward movement, a burst, and a return movement. ACT-R's normal
feature preparation and timing noise also apply. These are model predictions,
not measured movement times.

Run `sh tests/act-touch-prediction-smoke.sh` from a compiled Apple Silicon macOS
checkout to build generated scripts without opening an SWT window. The test and runs them through the bundled ACT-R image. It checks all gesture
types, transitions, left/right timeline entries, hold and release, repeated
positions, invalid contact sequences, inherited swipe speed, and sensitivity
to swipe speed, pinch range, and rotation angle. `tests/act-touch-motor-probe.sh`
exercises the request and contact adapter directly; `tests/act-touch-cogtool-probe.sh`
checks it with the real CogTool device. `tests/act-touch-timing-probe.sh` checks
the modern equations, and `tests/act-touch-modern-reference.sh` runs the
installed ACT-R 7 demo. For its two rotations, the calculation's finish times
after preparation match the demo trace within 2 ms with matched defaults and
timing noise disabled. This is a narrow implementation check; the complete
task predictions still need validation against observed human performance,
including the paper and other touch studies.
