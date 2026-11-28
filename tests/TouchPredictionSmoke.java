package edu.cmu.cs.hcii.cogtool.model;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Headless end-to-end check of generated touch scripts and the ACT-R image.
 * Frame normally constructs SWT colors, so allocate minimal frames without
 * that constructor for this test. No production objects use this shortcut. */
public class TouchPredictionSmoke {
    private static Frame frame(String name, Design design) throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Frame frame = (Frame) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Frame.class);
        frame.name = name;
        frame.design = design;
        frame.widgets = new LinkedHashSet<IWidget>();
        frame.eltGroups = new LinkedHashSet<FrameElementGroup>();
        frame.devices = new LinkedHashMap<DeviceType, InputDevice>();
        frame.incidentTransitions = new HashSet<Transition>();
        frame.speakerText = "";
        frame.listenTimeInSecs = Frame.NO_LISTEN_TIME;
        return frame;
    }

    private static class Run {
        String model;
        String trace;
        double elapsed;
        int exitCode;
        List<ResultStep> steps;
        Script script;
    }

    private static Run run(TouchGesture... gestures) throws Exception {
        return runWithParameters(null, gestures);
    }

    private static Run runWithParameters(Map<String, Object> parameters, TouchGesture... gestures) throws Exception {
        AAction[] actions = new AAction[gestures.length];
        for (int i = 0; i < gestures.length; i++) actions[i] = new TapAction(gestures[i]);
        return runActions(parameters, actions);
    }

    private static Run runActions(Map<String, Object> parameters, AAction... actions) throws Exception {
        Set<DeviceType> devices = new HashSet<DeviceType>();
        devices.add(DeviceType.Touchscreen);
        Design design = new Design("touch", devices);
        Frame[] frames = new Frame[actions.length + 1];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = frame("Frame" + i, design);
            design.frames.add(frames[i]);
        }
        Task task = new Task("touch task");
        TaskApplication application = new TaskApplication(task, design);
        Demonstration demo = application.getDemonstration();
        demo.setStartFrame(frames[0]);
        demo.setStartFrameChosen(true);
        List<AScriptStep> demoSteps = new ArrayList<AScriptStep>();
        for (int i = 0; i < actions.length; i++) {
            Widget widget = new Widget(new DoubleRectangle(100, 100, 100, 100), WidgetType.Button);
            widget.setName("button" + i);
            widget.setTitle("button" + i);
            widget.setFrame(frames[i]);
            frames[i].widgets.add(widget);
            AScriptStep step = new TransitionScriptStep(
                new Transition(widget, frames[i + 1], actions[i]));
            demo.appendStep(step);
            demoSteps.add(step);
        }
        Script script = new Script(demo, KLMCognitiveGenerator.ONLY);
        List<DefaultModelGeneratorState> states = new ArrayList<DefaultModelGeneratorState>();
        DefaultModelGeneratorState state = demo.getInitialState();
        for (AScriptStep step : demoSteps) {
            state = KLMCognitiveGenerator.ONLY.generateScriptSteps(step, state, new ArrayList<String>(), states);
        }
        script.replaceStepStates(0, states);
        File model = File.createTempFile("cogtool-touch-test-", ".lisp");
        File output = File.createTempFile("cogtool-touch-trace-", ".log");
        try {
            new ACTRPredictionAlgo().outputModel(design, task, frames[0], script, model, parameters);
            String code = new String(Files.readAllBytes(model.toPath()), StandardCharsets.US_ASCII);
            File root = new File(System.getProperty("user.dir"));
            Process process = new ProcessBuilder(new File(root, "clisp-mac-arm64/lisp.run").getPath(),
                "-M", new File(root, "clisp-mac-arm64/actr6.mem").getPath(), "-q", "-norc",
                "-on-error", "exit", "-i", model.getPath()).redirectErrorStream(true)
                .redirectOutput(output).start();
            process.getOutputStream().close();
            int exitCode = process.waitFor();
            List<String> lines = Files.readAllLines(output.toPath(), StandardCharsets.UTF_8);
            Run result = new Run();
            result.model = code;
            result.script = script;
            result.exitCode = exitCode;
            result.trace = String.join("\n", lines);
            result.steps = new ACTRTraceParser().parseTrace(lines);
            Matcher stopped = Pattern.compile("(?m)^\\s*([0-9.]+)\\s+------+\\s+Stopped because no events left to process").matcher(result.trace);
            result.elapsed = stopped.find() ? Double.parseDouble(stopped.group(1)) : -1;
            return result;
        } finally {
            model.delete();
            output.delete();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void completed(Run run, int destination, String operation, boolean left) {
        check(run.exitCode == 0 && run.elapsed >= 0, "Model did not finish: " + run.trace);
        check(run.trace.contains("TRANSITION-TO \"Frame" + destination + "\""), "Missing destination frame");
        String resource = left ? ResultStep.MOTOR_LEFT_EXEC_RESOURCE : ResultStep.MOTOR_RIGHT_EXEC_RESOURCE;
        boolean found = false;
        for (ResultStep step : run.steps) {
            if (step.operation.equals(operation) && step.resource.equals(resource) && step.duration > 0) found = true;
        }
        check(found, "Missing motor timeline entry " + operation + " / " + resource);
        String script = run.model.substring(run.model.indexOf(";; ==== Script ===="));
        check(!script.contains("isa hand-to-mouse"), "Gesture incorrectly homed to mouse");
    }

    public static void main(String[] args) throws Exception {
        TouchGesture.Hand l = TouchGesture.Hand.LEFT, r = TouchGesture.Hand.RIGHT;
        TouchGesture.Finger i = TouchGesture.Finger.INDEX, m = TouchGesture.Finger.MIDDLE;
        Run tap = run(TouchGesture.tap(TouchGesture.Kind.TAP, l, m));
        completed(tap, 1, "Touch TAP", true);
        APredictionResult prediction = new ACTRPredictionAlgo().prepareComputation(tap.script).compute().completeWork();
        check(prediction.getResultState() == APredictionResult.IS_COMPUTED && prediction instanceof TimePredictionResult,
              "CogTool prediction pipeline did not compute: " + prediction.getErrorLines());
        check(Math.abs(((TimePredictionResult) prediction).getTaskTime() - tap.elapsed) < 0.001,
              "Prediction pipeline returned a different task time");
        check(tap.trace.contains("COGTOUCH-SET-POSITION LEFT #(204.0 150.0)"),
              "Selected middle finger was not positioned on the target");
        AScriptStep owner = tap.script.getDemonstration().getStepAt(0);
        ActionScriptStep oldHome = new ActionScriptStep(owner,
            new HomeAction(HandLocation.RIGHT_HAND, HandLocation.OnMouse), null, false);
        tap.script.getStepStates().add(0, new DefaultModelGeneratorState(oldHome));
        boolean oldScriptRejected = false;
        try {
            new ACTRPredictionAlgo().prepareComputation(tap.script);
        } catch (IPredictionAlgo.ComputationException expected) {
            oldScriptRejected = expected.getMessage().contains("Regenerate older gesture scripts");
        }
        check(oldScriptRejected, "Stale generated mouse-homing step was accepted");
        Run held = run(TouchGesture.tap(TouchGesture.Kind.TAP_HOLD, l, m),
                       TouchGesture.tap(TouchGesture.Kind.TAP_RELEASE, l, m));
        completed(held, 2, "Touch HOLD", true);
        completed(held, 2, "Touch RELEASE", true);
        Run slow = run(TouchGesture.swipe(l, i, 2, 1000, 0, 1));
        Run fast = run(TouchGesture.swipe(l, i, 2, 1000, 0, 5));
        completed(slow, 1, "Touch SWIPE", true);
        check(slow.elapsed > fast.elapsed + 1.0, "Swipe speed did not affect prediction");
        Map<String, Object> parameters = new HashMap<String, Object>();
        parameters.put("*cogtouch-swipe-speed*", 1);
        Run inheritedSlow = runWithParameters(parameters, TouchGesture.swipe(l, i, 2, 1000, 0, 0));
        parameters.put("*cogtouch-swipe-speed*", 5);
        Run inheritedFast = runWithParameters(parameters, TouchGesture.swipe(l, i, 2, 1000, 0, 0));
        completed(inheritedFast, 1, "Touch SWIPE", true);
        check(inheritedSlow.elapsed > inheritedFast.elapsed + 1.0, "Default swipe speed was ignored");
        Run repeated = run(TouchGesture.tap(TouchGesture.Kind.TAP, l, i),
                           TouchGesture.tap(TouchGesture.Kind.TAP, l, i));
        completed(repeated, 2, "Touch TAP", true);
        check(repeated.trace.indexOf("CT-MOVE-HAND LEFT") == repeated.trace.lastIndexOf("CT-MOVE-HAND LEFT"),
              "An unchanged touch position should not create a second movement");
        Run pinchSmall = run(TouchGesture.pinch(r, i, 20, 50));
        Run pinchLarge = run(TouchGesture.pinch(r, i, 20, 500));
        completed(pinchLarge, 1, "Touch PINCH", false);
        check(pinchLarge.elapsed > pinchSmall.elapsed + 0.1, "Pinch range did not affect prediction");
        Run rotationSmall = run(TouchGesture.rotate(r, i, 0.785));
        Run rotationLarge = run(TouchGesture.rotate(r, i, -1.57));
        completed(rotationLarge, 1, "Touch ROTATE", false);
        check(rotationLarge.elapsed > rotationSmall.elapsed + 0.1, "Rotation angle did not affect prediction");
        Run legacy = runActions(null, new TapAction(TapPressType.Tap));
        check(legacy.exitCode == 0 && legacy.elapsed >= 0 &&
              legacy.trace.contains("TRANSITION-TO \"Frame1\"") &&
              !legacy.model.contains("(defun cogtouch-reset"), "Legacy touch prediction changed");
        boolean mixedRejected = false;
        try {
            runActions(null, new TapAction(TouchGesture.tap(TouchGesture.Kind.TAP, l, i)),
                       new TapAction(TapPressType.Tap));
        } catch (IPredictionAlgo.ComputationException expected) {
            mixedRejected = expected.getMessage().contains("cannot yet be predicted");
        }
        check(mixedRejected, "Mixed legacy and ACT-Touch actions were accepted");
        boolean rejected = false;
        try {
            run(TouchGesture.tap(TouchGesture.Kind.TAP_RELEASE, l, m));
        } catch (IPredictionAlgo.ComputationException expected) {
            rejected = expected.getMessage().contains("not held");
        }
        check(rejected, "Invalid release was not rejected before starting ACT-R");
        System.out.println("Touch prediction smoke test passed: " + Arrays.asList(tap.elapsed, held.elapsed,
            slow.elapsed, fast.elapsed, pinchSmall.elapsed, pinchLarge.elapsed, rotationSmall.elapsed, rotationLarge.elapsed));
    }
}
