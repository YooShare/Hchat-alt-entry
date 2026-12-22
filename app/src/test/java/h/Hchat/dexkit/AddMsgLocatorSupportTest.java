package h.Hchat.dexkit;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AddMsgLocatorSupportTest {
    public static class Message {
        public Object e;
        public Object f;
        public Object h;
        public int i;
    }

    public static class Owner {
        public void handle(String talker, Message message) {
        }
    }

    public static class FieldCollisionOwner extends Message {
        public void unrelated(String value) {
        }
    }

    public abstract static class AbstractOwner {
        public abstract void handle(Message message);
    }

    @Test
    public void validatesMessageParameterNotHandlerFields() {
        assertTrue(AddMsgLocatorSupport.isOwnerClass(Owner.class));
        assertFalse(AddMsgLocatorSupport.isOwnerClass(FieldCollisionOwner.class));
    }

    @Test
    public void rejectsMissingAndAbstractHandlers() {
        assertFalse(AddMsgLocatorSupport.isOwnerClass(null));
        assertFalse(AddMsgLocatorSupport.isOwnerClass(AbstractOwner.class));
    }
}
