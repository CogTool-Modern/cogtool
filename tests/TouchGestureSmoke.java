import edu.cmu.cs.hcii.cogtool.model.TouchGesture;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Finger;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Hand;
import edu.cmu.cs.hcii.cogtool.model.TouchGesture.Kind;
import java.util.HashSet;

/** Checks the value and validation rules used for touch gestures. */
public class TouchGestureSmoke {
    private static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    private static void rejects(Runnable operation) {
        try { operation.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid gesture was accepted");
    }

    public static void main(String[] args) {
        TouchGesture swipe = TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, 75, 0, 3);
        TouchGesture same = TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, 75, -0.0, 3);
        require(swipe.equals(same) && swipe.hashCode() == same.hashCode());
        HashSet<TouchGesture> set = new HashSet<TouchGesture>();
        set.add(swipe);
        set.add(same);
        set.add(TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, 75, 1, 3));
        set.add(TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 3, 75, 0, 3));
        set.add(TouchGesture.swipe(Hand.LEFT, Finger.INDEX, 2, 75, 0, 3));
        set.add(TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, 75, 0, 5));
        require(set.size() == 5);
        require(TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 1, 75, 0, 0).speed == 0);
        require(!TouchGesture.pinch(Hand.RIGHT, Finger.INDEX, 20, 50).equals(
                 TouchGesture.pinch(Hand.RIGHT, Finger.INDEX, 50, 20)));
        require(!TouchGesture.rotate(Hand.RIGHT, Finger.INDEX, 1).equals(
                 TouchGesture.rotate(Hand.RIGHT, Finger.INDEX, -1)));
        require(!TouchGesture.tap(Kind.TAP_HOLD, Hand.RIGHT, Finger.INDEX).equals(
                 TouchGesture.tap(Kind.TAP_RELEASE, Hand.RIGHT, Finger.INDEX)));
        TouchGesture[] cases = { swipe,
            TouchGesture.tap(Kind.TAP, Hand.LEFT, Finger.PINKIE),
            TouchGesture.tap(Kind.TAP_HOLD, Hand.RIGHT, Finger.INDEX),
            TouchGesture.tap(Kind.TAP_RELEASE, Hand.RIGHT, Finger.THUMB),
            TouchGesture.pinch(Hand.LEFT, Finger.RING, 100, 20),
            TouchGesture.rotate(Hand.RIGHT, Finger.INDEX, -Math.PI) };
        for (TouchGesture value : cases) require(value.equals(TouchGesture.decode(value.encode())));
        rejects(() -> TouchGesture.decode("SWIPE,RIGHT,INDEX,2,3,75,0,0,0,1"));
        rejects(() -> TouchGesture.decode("malformed"));
        rejects(() -> TouchGesture.swipe(Hand.RIGHT, Finger.RING, 4, 75, 0, 3));
        rejects(() -> TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, 75, 0, 6));
        rejects(() -> TouchGesture.swipe(Hand.RIGHT, Finger.INDEX, 2, -1, 0, 3));
        rejects(() -> TouchGesture.pinch(Hand.RIGHT, Finger.THUMB, 20, 50));
        rejects(() -> TouchGesture.rotate(Hand.RIGHT, Finger.INDEX, Double.NaN));
        System.out.println("Touch gesture values and validation passed");
    }
}
