/*
 * Copyright (c) 2026 CogTool contributors.
 * Licensed under the GNU Lesser General Public License, version 2.1 or later.
 */
package edu.cmu.cs.hcii.cogtool.view;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Text;

import edu.cmu.cs.hcii.cogtool.model.TouchGesture;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Finger;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Hand;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Kind;

/** Edits one ACT-Touch gesture without modifying the original until accepted. */
final class TouchGestureDialog
{
    private TouchGesture result;

    TouchGesture open(Shell parent, TouchGesture initial)
    {
        Shell shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
        shell.setText("Touch gesture");
        shell.setLayout(new GridLayout(2, false));
        Label notice = new Label(shell, SWT.WRAP);
        notice.setText("ACT-Touch gesture predictions are not yet available.");
        notice.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));

        Combo kind = combo(shell, "Gesture", new String[] {
            "Tap", "Tap and hold", "Release", "Swipe", "Pinch / spread", "Rotate" });
        Combo hand = combo(shell, "Hand", new String[] { "Left", "Right" });
        Combo finger = combo(shell, "Finger", new String[] { "Index", "Middle", "Ring", "Pinkie", "Thumb" });
        Label countLabel = label(shell, "Swipe fingers");
        Spinner count = new Spinner(shell, SWT.BORDER);
        count.setMinimum(1); count.setMaximum(5);
        Label speedLabel = label(shell, "Swipe speed");
        Combo speed = new Combo(shell, SWT.DROP_DOWN | SWT.READ_ONLY);
        speed.setItems(new String[] { "Model default", "1 (slowest)", "2", "3", "4", "5 (fastest)" });
        speed.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Label distanceLabel = label(shell, "Swipe distance (px)");
        Text distance = text(shell);
        Label directionLabel = label(shell, "Swipe direction (radians)");
        Text direction = text(shell);
        Label startLabel = label(shell, "Pinch start width (px)");
        Text start = text(shell);
        Label endLabel = label(shell, "Pinch end width (px)");
        Text end = text(shell);
        Label rotationLabel = label(shell, "Rotation (radians; + clockwise)");
        Text rotation = text(shell);

        kind.select(initial.kind.ordinal());
        hand.select(initial.hand.ordinal());
        finger.select(initial.finger.ordinal());
        count.setSelection(initial.kind == Kind.SWIPE ? initial.fingerCount : 1);
        speed.select(initial.kind == Kind.SWIPE ? initial.speed : 0);
        distance.setText(Double.toString(initial.kind == Kind.SWIPE ? initial.distance : 75));
        direction.setText(Double.toString(initial.kind == Kind.SWIPE ? initial.direction : 0));
        start.setText(Double.toString(initial.kind == Kind.PINCH ? initial.startWidth : 30));
        end.setText(Double.toString(initial.kind == Kind.PINCH ? initial.endWidth : 60));
        rotation.setText(Double.toString(initial.kind == Kind.ROTATE ? initial.rotation : Math.PI / 2));

        Runnable update = () -> {
            Kind selected = Kind.values()[kind.getSelectionIndex()];
            boolean swipe = selected == Kind.SWIPE;
            boolean pinch = selected == Kind.PINCH;
            boolean rotate = selected == Kind.ROTATE;
            countLabel.setEnabled(swipe); count.setEnabled(swipe);
            speedLabel.setEnabled(swipe); speed.setEnabled(swipe);
            distanceLabel.setEnabled(swipe); distance.setEnabled(swipe);
            directionLabel.setEnabled(swipe); direction.setEnabled(swipe);
            startLabel.setEnabled(pinch); start.setEnabled(pinch);
            endLabel.setEnabled(pinch); end.setEnabled(pinch);
            rotationLabel.setEnabled(rotate); rotation.setEnabled(rotate);
        };
        kind.addListener(SWT.Selection, e -> update.run());
        update.run();

        Composite buttons = new Composite(shell, SWT.NONE);
        buttons.setLayoutData(new GridData(SWT.END, SWT.CENTER, true, false, 2, 1));
        buttons.setLayout(new GridLayout(2, true));
        Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK");
        Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Cancel");
        shell.setDefaultButton(ok);
        cancel.addListener(SWT.Selection, e -> shell.close());
        ok.addListener(SWT.Selection, e -> {
            try {
                Kind k = Kind.values()[kind.getSelectionIndex()];
                Hand h = Hand.values()[hand.getSelectionIndex()];
                Finger f = Finger.values()[finger.getSelectionIndex()];
                switch (k) {
                    case SWIPE:
                        result = TouchGesture.swipe(h, f, count.getSelection(),
                            Double.parseDouble(distance.getText()), Double.parseDouble(direction.getText()),
                            speed.getSelectionIndex()); break;
                    case PINCH:
                        result = TouchGesture.pinch(h, f, Double.parseDouble(start.getText()),
                            Double.parseDouble(end.getText())); break;
                    case ROTATE:
                        result = TouchGesture.rotate(h, f, Double.parseDouble(rotation.getText())); break;
                    default: result = TouchGesture.tap(k, h, f); break;
                }
                shell.close();
            } catch (IllegalArgumentException ex) {
                MessageBox error = new MessageBox(shell, SWT.ICON_ERROR | SWT.OK);
                error.setText("Invalid gesture");
                error.setMessage("Check the gesture values. " + ex.getMessage());
                error.open();
            }
        });
        shell.pack();
        shell.open();
        while (!shell.isDisposed()) {
            if (!parent.getDisplay().readAndDispatch()) parent.getDisplay().sleep();
        }
        return result;
    }

    private static Label label(Composite parent, String value)
    {
        Label label = new Label(parent, SWT.NONE); label.setText(value); return label;
    }
    private static Text text(Composite parent)
    {
        Text value = new Text(parent, SWT.BORDER);
        value.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        return value;
    }
    private static Combo combo(Composite parent, String title, String[] values)
    {
        label(parent, title);
        Combo value = new Combo(parent, SWT.DROP_DOWN | SWT.READ_ONLY);
        value.setItems(values);
        value.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        return value;
    }
}
