;;; ACT-Touch-style motor requests for CogTool's ACT-R 6 image.
;;; Requires cogtool-act-touch-timing.lisp and is loaded before define-model.
;;; Finger positions are pixels; index-finger hand positions follow ACT-Touch's
;;; default left/right starting positions. A hand move translates all fingers.

(defvar *cogtouch-left-start* '(0 300))
(defvar *cogtouch-right-start* '(1024 300))
(defvar *cogtouch-swipe-speed* 3)
(defvar *cogtouch-ppi* 72)
(defvar *cogtouch-swipe-width* 500)
(defvar *cogtouch-finger-height* 1)
(defvar *cogtouch-thumb-width* 1)
(defvar *cogtouch-finger-spacing* 0.75)
(defvar *cogtouch-rotation-width* 5)
(defvar *cogtouch-positions* nil)
(defvar *cogtouch-contacts* nil)

(defun cogtouch-reset ()
  (setf *cogtouch-positions* (make-hash-table)
        *cogtouch-contacts* (make-hash-table :test #'equal))
  (setf (gethash 'left *cogtouch-positions*) (coerce *cogtouch-left-start* 'vector)
        (gethash 'right *cogtouch-positions*) (coerce *cogtouch-right-start* 'vector)))

(defun cogtouch-position (hand)
  (or (and *cogtouch-positions* (gethash hand *cogtouch-positions*))
      (error "Touch hand ~s has no starting position" hand)))

(defun cogtouch-finger-offset (hand finger)
  ;; Standard ACT-Touch offsets, with the hand's index finger as origin.
  (let* ((spacing (* (ppi (current-device-interface)) *cogtouch-finger-spacing*))
         (sign (if (eq hand 'right) 1 -1))
         (x (case finger (index 0) (middle 1) (ring 2) (pinkie 3) (thumb -1)))
         (y (if (eq finger 'thumb) 2 0)))
    (vector (* sign x spacing) (* y spacing))))

(defun cogtouch-down-p (hand finger)
  (and *cogtouch-contacts* (gethash (list hand finger) *cogtouch-contacts*)))

(defun cogtouch-fingers (finger count)
  (let* ((all '(index middle ring pinkie thumb))
         (tail (member finger all)))
    (unless (and tail (integerp count) (> count 0) (<= count (length tail)))
      (error "Invalid touch finger/count: ~s ~s" finger count))
    (subseq tail 0 count)))

(defun cogtouch-validate (style hand finger &optional count)
  (unless (member hand '(left right)) (error "Invalid touch hand: ~s" hand))
  (unless (member finger '(index middle ring pinkie thumb))
    (error "Invalid touch finger: ~s" finger))
  (case style
    (ct-release
     (unless (cogtouch-down-p hand finger)
       (error "Cannot release ~s ~s: finger is not down" hand finger)))
    (otherwise
     (dolist (f (case style
                  ((ct-pinch ct-rotate)
                   (when (eq finger 'thumb) (error "Touch gesture needs a finger and thumb"))
                   (list finger 'thumb))
                  (ct-swipe (cogtouch-fingers finger count))
                  (t (list finger))))
       (when (cogtouch-down-p hand f)
         (error "Cannot perform ~s: ~s ~s is down" style hand f))))))

(defun cogtouch-set-position (hand position)
  (setf (gethash hand *cogtouch-positions*) position))

(defun cogtouch-dispatch (style hand finger destination)
  ;; The destination is captured when the request is prepared, since the
  ;; CogTool side-channel may be updated before the motor event is delivered.
  (case style
    (ct-hold (setf (gethash (list hand finger) *cogtouch-contacts*) t))
    (ct-release (remhash (list hand finger) *cogtouch-contacts*)))
  (transition destination (current-device)))

(def-additional-params hand-to-mouse (params)
  (declare (ignore params))
  (when (get-cogtool-plist :use-stylus) (list 'stylus)))

;;; When the same hand alternates between the stylus model and ACT-Touch,
;;; use the ACT-Touch hand-to-touch position (6,9) and target width 4 in
;;; ACT-R motor coordinates. A separate stylus pickup/put-down time is not
;;; included; the stylus remains available at its previous cursor position.
(defstyle ct-hand-to-touch hand-ply hand finger r theta)

(defmethod queue-output-events ((motor motor-module) (movement ct-hand-to-touch))
  (call-next-method)
  (schedule-event-relative
   (exec-time movement) 'cogtouch-set-position :module :motor :output 'medium
   :params (list (hand movement)
                 (coerce (if (eq (hand movement) 'right)
                             *cogtouch-right-start* *cogtouch-left-start*) 'vector))))

(defun ct-hand-to-touch-request (motor spec)
  (let* ((hand (verify-single-explicit-value (chunk-spec-slot-spec spec 'hand)
                                             :motor 'ct-hand-to-touch 'hand))
         (current (ecase hand (right (right-hand motor)) (left (left-hand motor))))
         (movement (xy-to-polar (loc current) #(6 9))))
    (if (zerop (vr movement))
        (cogtouch-set-position hand (coerce (if (eq hand 'right)
                                                *cogtouch-right-start* *cogtouch-left-start*) 'vector))
      (progn
        (emit-trace 'MOTOR 'CT-HAND-TO-TOUCH hand)
        (prepare-movement motor
                          (make-instance 'ct-hand-to-touch :hand hand :finger :dummy
                                         :r (vr movement) :theta (vtheta movement)
                                         :target-width 4.0))))))

;;; A movement to the target uses a separate virtual touch-hand position and
;;; does not generate a frame transition. Hand-ply supplies ACT-R's normal
;;; cursor Fitts coefficient, feature preparation, and motor finish time.
(defstyle ct-move hand-ply hand finger r theta)
(defmethod queue-output-events ((motor motor-module) (movement ct-move))
  (declare (ignore motor))
  (schedule-event-relative (exec-time movement) 'cogtouch-set-position
                           :module :motor :output 'medium
                           :params (list (hand movement)
                                         (target-coords movement))))

;;; target-coords is normally a slot of cursor-ply, not hand-ply.
(defclass ct-target-move (ct-move)
  ((target-coords :accessor target-coords :initarg :target-coords)))

(defun ct-move-request (motor spec)
  (let* ((hand (verify-single-explicit-value (chunk-spec-slot-spec spec 'hand)
                                             :motor 'ct-move 'hand))
         (location (verify-single-explicit-value (chunk-spec-slot-spec spec 'loc)
                                                 :motor 'ct-move 'loc))
         (finger (verify-single-explicit-value (chunk-spec-slot-spec spec 'finger)
                                               :motor 'ct-move 'finger))
         (vision (get-module :vision))
         (feature (or (and (chunk-visicon-entry location)
                           (gethash (chunk-visicon-entry location) (visicon vision)))
                      location))
         (position (cogtouch-position hand))
         (offset (cogtouch-finger-offset hand finger))
         (finger-position (vector (+ (px position) (px offset))
                                  (+ (py position) (py offset))))
         (target (xy-loc feature))
         (movement (xy-to-polar finger-position target))
         (width (pm-angle-to-pixels (approach-width feature (vtheta movement)))))
    (unless (member hand '(left right)) (error "Invalid touch hand ~s" hand))
    ;; A move to the current position is a no-op in the ACT-Touch reference.
    (unless (zerop (vr movement))
      (emit-trace 'MOTOR 'CT-MOVE-HAND hand)
      (prepare-movement motor
                        (make-instance 'ct-target-move :hand hand :finger :dummy
                                       :r (vr movement) :theta (vtheta movement)
                                       :target-width width
                                       :target-coords (vector (- (px target) (px offset))
                                                              (- (py target) (py offset))))))))

(defstyle ct-tap () hand finger)
(defstyle ct-hold ct-tap hand finger)
(defstyle ct-release ct-tap hand finger)

(defmethod feat-differences ((a ct-tap) (b ct-tap))
  (cond ((not (eq (hand a) (hand b))) 2)
        ((not (eq (finger a) (finger b))) 1)
        (t 0)))

(defmethod compute-exec-time ((motor motor-module) (movement ct-tap))
  (declare (ignore movement))
  (cogtouch-tap-exec-time motor (ppi (current-device-interface))
                          *cogtouch-finger-height* (peck-fitts-coeff motor)))
(defmethod compute-exec-time ((motor motor-module) (movement ct-release))
  (declare (ignore movement))
  (cogtouch-release-exec-time motor))

(defclass ct-motion (hfrt-movement) ((ct-move-time :accessor ct-move-time)))
(defstyle ct-swipe ct-motion hand finger r theta num-fngrs swipe-speed)
(defstyle ct-pinch ct-motion hand finger ct-start-width ct-end-width)
(defstyle ct-rotate ct-motion hand finger ct-rotation)

(defmethod feat-differences ((a ct-motion) (b ct-motion))
  ;; Count changed parameters when consecutive requests use the same style.
  (if (not (eq (type-of a) (type-of b)))
      (num-possible-feats a)
    (count-if-not (lambda (feature) (equal (slot-value a feature) (slot-value b feature)))
                  (feature-slots a))))

(defmethod compute-exec-time ((motor motor-module) (movement ct-motion))
  (setf (ct-move-time movement)
        (typecase movement
          (ct-swipe (cogtouch-swipe-move-time motor (r movement) (swipe-speed movement)
                                                *cogtouch-swipe-width*))
          (ct-pinch (cogtouch-pinch-move-time motor (ct-start-width movement)
                                                (ct-end-width movement)
                                                (ppi (current-device-interface))
                                                *cogtouch-thumb-width*))
          (ct-rotate
           ;; ACT-Touch uses standard hand offsets. The diameter cancels from
           ;; the Fitts ratio; a positive diameter keeps the units explicit.
           (cogtouch-rotate-move-time motor (ct-rotation movement)
                                       (* (ppi (current-device-interface))
                                          *cogtouch-finger-spacing*)
                                       *cogtouch-rotation-width*))))
  (cogtouch-movement-exec-time motor (ct-move-time movement)))

(defmethod compute-finish-time ((motor motor-module) (movement ct-motion))
  (cogtouch-movement-finish-time motor (exec-time movement) (ct-move-time movement)))

(defmethod queue-output-events ((motor motor-module) (movement ct-tap))
  (declare (ignore motor))
  (schedule-event-relative (exec-time movement) 'cogtouch-dispatch
                           :module :motor :output 'medium
                           :params (list (intern (symbol-name (style-name movement))) (hand movement)
                                         (finger movement)
                                         (getf *cogtool-plist* :destination-frame))))
(defmethod queue-output-events ((motor motor-module) (movement ct-motion))
  (declare (ignore motor))
  (schedule-event-relative (exec-time movement) 'cogtouch-dispatch
                           :module :motor :output 'medium
                           :params (list (intern (symbol-name (style-name movement))) (hand movement)
                                         (finger movement)
                                         (getf *cogtool-plist* :destination-frame))))

;;; In this ACT-R image manual requests use an older spec API than ACT-Touch 3.
(defun ct-request (motor spec)
  (declare (ignore motor))
  (let* ((style (chunk-spec-chunk-type spec))
         (features (case style
                     ((ct-tap ct-hold ct-release) '(hand finger))
                     (ct-swipe '(hand finger r theta num-fngrs swipe-speed))
                     (ct-pinch '(hand finger ct-start-width ct-end-width))
                     (ct-rotate '(hand finger ct-rotation))))
         (values (loop for feature in features collect
                       (if (slot-in-chunk-spec-p spec feature)
                           (verify-single-explicit-value
                            (chunk-spec-slot-spec spec feature) :motor style feature)
                         (case feature
                           (hand 'right) (finger 'index) (num-fngrs 1)
                           (swipe-speed *cogtouch-swipe-speed*) (otherwise nil))))))
    (unless (and features (every #'identity values))
      (error "Missing touch gesture parameter in ~s" style))
    (cogtouch-validate style (first values) (second values)
                       (and (eq style 'ct-swipe) (fifth values)))
    (schedule-event-relative 0 style :destination :motor :module :motor :output 'high
                             :params (loop for feature in features for value in values
                                           append (list (intern (symbol-name feature) :keyword) value)))))

(extend-manual-requests-fct '((ct-hand-to-touch (:include motor-command)) (hand right)) 'ct-hand-to-touch-request)
(extend-manual-requests-fct '((ct-move (:include motor-command)) (hand right) (finger index) loc) 'ct-move-request)
(extend-manual-requests-fct '((ct-tap (:include motor-command)) (hand right) (finger index)) 'ct-request)
(extend-manual-requests-fct '((ct-hold (:include motor-command)) (hand right) (finger index)) 'ct-request)
(extend-manual-requests-fct '((ct-release (:include motor-command)) (hand right) (finger index)) 'ct-request)
(extend-manual-requests-fct '((ct-swipe (:include motor-command)) (hand right) (finger index) r theta (num-fngrs 1) swipe-speed) 'ct-request)
(extend-manual-requests-fct '((ct-pinch (:include motor-command)) (hand right) (finger index) ct-start-width ct-end-width) 'ct-request)
(extend-manual-requests-fct '((ct-rotate (:include motor-command)) (hand right) (finger index) ct-rotation) 'ct-request)
