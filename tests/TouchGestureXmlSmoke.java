package edu.cmu.cs.hcii.cogtool.model;

import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.Method;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import edu.cmu.cs.hcii.cogtool.ui.ActionProperties;
import edu.cmu.cs.hcii.cogtool.util.XMLOutput;

/** Checks editor property construction and XML interchange of touch actions. */
public class TouchGestureXmlSmoke {
    public static void main(String[] args) throws Exception {
        TouchGesture[] gestures = {
            TouchGesture.tap(TouchGesture.Kind.TAP, TouchGesture.Hand.RIGHT, TouchGesture.Finger.INDEX),
            TouchGesture.tap(TouchGesture.Kind.TAP_HOLD, TouchGesture.Hand.LEFT, TouchGesture.Finger.MIDDLE),
            TouchGesture.tap(TouchGesture.Kind.TAP_RELEASE, TouchGesture.Hand.LEFT, TouchGesture.Finger.MIDDLE),
            TouchGesture.swipe(TouchGesture.Hand.RIGHT, TouchGesture.Finger.INDEX, 2, 150, -1.57, 4),
            TouchGesture.pinch(TouchGesture.Hand.LEFT, TouchGesture.Finger.INDEX, 30, 60),
            TouchGesture.rotate(TouchGesture.Hand.RIGHT, TouchGesture.Finger.RING, -1.57)
        };
        Method parse = ImportCogToolXML.class.getDeclaredMethod("parseTouchscreenAction", Node.class);
        parse.setAccessible(true);
        for (TouchGesture gesture : gestures) {
            ActionProperties properties = new ActionProperties(ActionProperties.USE_TOUCHSCREEN);
            properties.tapAction = TapPressType.Gesture;
            properties.touchGesture = gesture;
            TapAction action = (TapAction) properties.buildAction();
            ActionProperties copy = new ActionProperties(ActionProperties.UNSET);
            copy.copyValues(properties);
            if (!action.equals(copy.buildAction())) throw new AssertionError("Property copy lost gesture");
            StringWriter writer = new StringWriter();
            ExportCogToolXML.outputAction(action, new XMLOutput(writer));
            Node node = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new InputSource(new StringReader(writer.toString()))).getDocumentElement();
            TapAction loaded = (TapAction) parse.invoke(new ImportCogToolXML(), node);
            if (!action.equals(loaded)) throw new AssertionError("XML lost gesture: " + writer);
        }
        Node bad = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
            new InputSource(new StringReader("<touchscreenAction action='gesture' gesture='invalid'/>")))
            .getDocumentElement();
        ImportCogToolXML importer = new ImportCogToolXML();
        if (parse.invoke(importer, bad) != null) throw new AssertionError("Malformed gesture was accepted");
        System.out.println("Gesture editor properties and XML round-trip passed");
    }
}
