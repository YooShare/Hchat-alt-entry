package h.Hchat.dexkit;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import h.Hchat.utils.KavaReflector;

/** AddMsg 缓存存的是处理器类；消息结构必须在其可执行方法的参数上校验。 */
final class AddMsgLocatorSupport {
    private AddMsgLocatorSupport() {
    }

    static boolean isOwnerClass(Class<?> owner) {
        if (owner == null) return false;
        for (Method method : KavaReflector.declaredMethods(owner)) {
            if (Modifier.isAbstract(method.getModifiers())) continue;
            for (Class<?> parameter : method.getParameterTypes()) {
                if (isMessageClass(parameter)) return true;
            }
        }
        return false;
    }

    private static boolean isMessageClass(Class<?> type) {
        if (type.isPrimitive() || type.isArray() || type == String.class
                || type == Boolean.class || Number.class.isAssignableFrom(type)) return false;
        return hasField(type, "e") && hasField(type, "f")
                && (hasField(type, "h") || hasField(type, "m"))
                && (hasField(type, "g") || hasField(type, "i"));
    }

    private static boolean hasField(Class<?> type, String name) {
        return KavaReflector.findFieldRecursive(type, name) != null;
    }
}
