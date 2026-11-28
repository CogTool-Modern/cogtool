;;; A small generated-model analogue using the real CogTool device and ACT-R 6.
(load "java/edu/cmu/cs/hcii/cogtool/resources/cogtool-actr.lisp")
(load "java/edu/cmu/cs/hcii/cogtool/resources/cogtool-act-touch-timing.lisp")
(load "java/edu/cmu/cs/hcii/cogtool/resources/cogtool-act-touch-motor.lisp")
(defun define-design ()
  (setf *cogtool-design* (make-instance 'cogtool-device))
  (let ((first (make-instance 'cogtool-frame :name "A"))
        (second (make-instance 'cogtool-frame :name "B")))
    (push (make-instance 'cogtool-widget :name "button in A" :title "button"
                         :x 100 :y 100 :width 100 :height 100 :wtype "cogtool-button")
          (widgets first))
    (setf (gethash "A" (frames *cogtool-design*)) first
          (gethash "B" (frames *cogtool-design*)) second)))
(define-cogtool-model (:start-with-mouse nil :timeout 10)
 (p set-frame =goal> isa klm state 1 ==> !eval! (set-cogtool-plist :destination-frame "A") =goal> state 2)
 (p find-target =goal> isa klm state 2 ?frame> name "A" status visible ==>
    +visual-location> isa visual-location value "button in A" =goal> state 3)
 (p move-touch =goal> isa klm state 3 =visual-location> isa visual-location value "button in A"
    ?manual> state free ?frame> name "A" status visible ==>
    +manual> isa ct-move hand left finger index loc =visual-location =goal> state 4)
 (p perform-touch =goal> isa klm state 4 ?manual> state free ?frame> name "A" status visible ==>
    !eval! (set-cogtool-plist :current-frame "A" :destination-frame "B")
    +manual> isa ct-swipe hand left finger index r 500 theta 0 num-fngrs 2 swipe-speed 2
    =goal> state 5)
 (p finish-touch =goal> isa klm state 5 ?manual> state free ?frame> name "B" ==>
    +goal> isa stop))
(cogtouch-reset)
(cogtool-run-model)
(unless (equal (name (curframe *cogtool-design*)) "B") (error "Touch transition did not fire"))
(unless (equalp (cogtouch-position 'left) #(150 150)) (error "Hand did not reach widget: ~s" (cogtouch-position 'left)))
(format t "CogTool touch transition probe passed~%")
