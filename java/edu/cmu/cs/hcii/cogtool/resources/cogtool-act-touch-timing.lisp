;;; ACT-Touch timing calculations for CogTool's ACT-R 6 motor module.
;;;
;;; Based on the timing equations in ACT-Touch 3.0 by Frank Tamborello,
;;; copyright 2012-2014 Cogscent, LLC (ACT-R extras/act-touch, LGPL 2.1 or
;;; later). These helpers deliberately do not install a touch
;;; device, schedule motor events, or implement finger/contact state.
;;; Distances and widths are pixels unless otherwise specified; rotation is
;;; in radians. The caller must validate the positive dimensions and speed.

(defun cogtouch-tap-exec-time (motor ppi finger-height peck-coeff)
  (+ (init-time motor)
     (max (burst-time motor)
          (rand-time (fitts motor peck-coeff
                            (pm-pixels-to-angle (* ppi finger-height)))))))

(defun cogtouch-release-exec-time (motor)
  (+ (init-time motor) (burst-time motor)))

(defun cogtouch-swipe-move-time (motor distance speed swipe-width)
  (max (burst-time motor)
       (fitts motor (/ 1.0 (* speed speed)) distance swipe-width)))

(defun cogtouch-pinch-move-time (motor start-width end-width ppi thumb-width)
  (max (burst-time motor)
       (fitts motor (peck-fitts-coeff motor)
              (abs (- start-width end-width)) (* ppi thumb-width))))

(defun cogtouch-rotate-move-time (motor rotation diameter rotate-width)
  (max (burst-time motor)
       (fitts motor (peck-fitts-coeff motor)
              (* 0.5 diameter (abs rotation))
              (* 0.5 diameter pi (/ rotate-width 180.0)))))

(defun cogtouch-movement-exec-time (motor move-time)
  (+ (init-time motor) (max (burst-time motor) (rand-time move-time))))

(defun cogtouch-movement-finish-time (motor exec-time move-time)
  (+ exec-time (burst-time motor)
     (max (burst-time motor) (rand-time move-time))))
