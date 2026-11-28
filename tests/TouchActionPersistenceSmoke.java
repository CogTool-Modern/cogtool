import java.io.StringReader;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.List;
import org.xml.sax.InputSource;
import edu.cmu.cs.hcii.cogtool.model.CogToolSerialization;
import edu.cmu.cs.hcii.cogtool.model.TapAction;
import edu.cmu.cs.hcii.cogtool.model.TapPressType;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Finger;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Hand;
import edu.cmu.cs.hcii.cogtool.util.ObjectLoader;
import edu.cmu.cs.hcii.cogtool.util.ObjectSaver;

/** Tests gesture action equality, duplication, and the normal object format. */
public class TouchActionPersistenceSmoke {
    public static void main(String[] args) throws Exception {
        CogToolSerialization init = CogToolSerialization.ONLY;
        if (!TapPressType.Tap.toString().equals("Stylus Tap") ||
            !new TapAction(TapPressType.Tap).getLocalizedString().equals("Stylus Tap")) {
            throw new AssertionError("Legacy tap is not labeled Stylus Tap");
        }
        if (!new TapAction(TouchGesture.tap(TouchGesture.Kind.TAP, Hand.RIGHT, Finger.INDEX))
                .getLocalizedString().startsWith("Finger ")) {
            throw new AssertionError("Finger gesture is not labeled distinctly");
        }
        TapAction original = new TapAction(TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, 75, 0, 0));
        TapAction different = new TapAction(TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 3, 75, 0, 0));
        if (original.equals(different)) throw new AssertionError("Distinct gestures collapsed");
        if (!original.equals(original.duplicate())) throw new AssertionError("Duplicate lost gesture");
        HashMap<TapAction, String> actions = new HashMap<TapAction, String>();
        actions.put(original, "swipe");
        actions.put(different, "other");
        if (actions.size() != 2) throw new AssertionError("Transition key collision");
        StringWriter text = new StringWriter();
        ObjectSaver saver = new ObjectSaver(text);
        saver.saveObject(original);
        saver.saveObject(new TapAction(TapPressType.Tap));
        saver.saveObject(actions);
        saver.finish();
        ObjectLoader.IAggregateLoader aggregates = new ObjectLoader.AAggregateLoader() {
            @Override public java.util.Map<?, ?> createMap(int size) { return new HashMap<Object, Object>(); }
        };
        List<Object> loaded = new ObjectLoader().load(new InputSource(new StringReader(text.toString())), aggregates);
        TapAction copy = (TapAction) loaded.get(0);
        if (!original.equals(copy) || !"swipe".equals(actions.get(copy))) {
            throw new AssertionError("Gesture did not round-trip as a transition key");
        }
        TapAction legacy = (TapAction) loaded.get(1);
        if (legacy.getGesture() != null || legacy.getTapPressType() != TapPressType.Tap) {
            throw new AssertionError("Legacy tap changed");
        }
        @SuppressWarnings("unchecked")
        HashMap<TapAction, String> loadedActions = (HashMap<TapAction, String>) loaded.get(2);
        if (loadedActions.size() != 2 || !"swipe".equals(loadedActions.get(original)) ||
            !"other".equals(loadedActions.get(different))) {
            throw new AssertionError("Persisted gesture keys did not round-trip");
        }
        StringWriter legacyText = new StringWriter();
        ObjectSaver legacySaver = new ObjectSaver(legacyText);
        legacySaver.saveObject(new TapAction(TapPressType.DoubleTap));
        legacySaver.finish();
        String currentHeader = "class=\"edu.cmu.cs.hcii.cogtool.model.TapAction\" version=\"1\"";
        String oldHeader = "class=\"edu.cmu.cs.hcii.cogtool.model.TapAction\" version=\"0\"";
        if (!legacyText.toString().contains(currentHeader)) throw new AssertionError("Unknown object format");
        String oldFormat = legacyText.toString().replace(currentHeader, oldHeader);
        TapAction old = (TapAction) new ObjectLoader()
            .load(new InputSource(new StringReader(oldFormat)), null).get(0);
        if (old.getGesture() != null || old.getTapPressType() != TapPressType.DoubleTap) {
            throw new AssertionError("Version 0 tap did not load");
        }
        System.out.println("Touch action persistence and identity passed");
    }
}
