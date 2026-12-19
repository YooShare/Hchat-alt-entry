package h.Hchat.dexkit;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import h.Hchat.utils.KavaReflector;
import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.result.ClassData;

/** 网络队列类形状判定。 */
final class DexFinderQueue {
    private DexFinderQueue() {
    }

    static Class<?> findFirstLikelyQueueClass(
            Collection<Class<?>> candidates,
            Class<?> receive,
            Class<?> receiveUnion,
            Class<?> open,
            Class<?> openUnion
    ) {
        for (Class<?> cl : candidates) {
            if (isQueueClassCandidate(cl, receive, receiveUnion, open, openUnion)) return cl;
        }
        return null;
    }

    static boolean isQueueClassCandidate(
            Class<?> cl,
            Class<?> receive,
            Class<?> receiveUnion,
            Class<?> open,
            Class<?> openUnion
    ) {
        if (cl != null && "com.tencent.mm.modelbase.s1".equals(cl.getName())) return true;
        return cl != null && isVerifiedQueueClassCandidate(cl, receive, receiveUnion, open, openUnion);
    }

    static int countQueueShapedMethods(Class<?> cl) {
        if (cl == null) return 0;
        int score = 0;
        try {
            Class<?> cur = cl;
            while (cur != null && cur != Object.class) {
                for (Method method : KavaReflector.declaredMethods(cur)) {
                    String name = method.getName();
                    if ("equals".equals(name) || "hashCode".equals(name) || "toString".equals(name)
                            || "wait".equals(name) || "notify".equals(name) || "notifyAll".equals(name)
                            || "cancel".equals(name) || "<init>".equals(name)) continue;
                    Class<?>[] params = method.getParameterTypes();
                    if (params == null || (params.length != 1 && params.length != 2)) continue;
                    if (params.length == 2 && params[1] != int.class && params[1] != Integer.class) continue;
                    Class<?> first = params[0];
                    if (first == null || first.isPrimitive() || first == String.class
                            || first == Object.class || first.isArray()) continue;
                    Class<?> rt = method.getReturnType();
                    if (rt == boolean.class || rt == Boolean.class || rt == int.class
                            || rt == Integer.class) score++;
                }
                cur = cur.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return score;
    }

    static boolean isNetworkRequestType(Class<?> type) {
        if (type == null || type.isPrimitive()) return false;
        try {
            Method getType = KavaReflector.findMethodRecursive(type, "getType");
            if (getType != null && getType.getParameterTypes().length == 0) {
                return getType.getReturnType() == int.class || getType.getReturnType() == Integer.class;
            }
            getType = type.getDeclaredMethod("getType");
            return getType.getParameterTypes().length == 0
                    && (getType.getReturnType() == int.class
                    || getType.getReturnType() == Integer.class);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isVerifiedQueueClassCandidate(
            Class<?> cl,
            Class<?> receive,
            Class<?> receiveUnion,
            Class<?> open,
            Class<?> openUnion
    ) {
        return cl != null && (hasSendMethodForRequests(cl, receive, receiveUnion, open, openUnion)
                || hasQueueLikeDispatchMethod(cl));
    }

    private static boolean hasSendMethodForRequests(
            Class<?> cl,
            Class<?> receive,
            Class<?> receiveUnion,
            Class<?> open,
            Class<?> openUnion
    ) {
        return hasSendMethodForRequest(cl, receive)
                || hasSendMethodForRequest(cl, receiveUnion)
                || hasSendMethodForRequest(cl, open)
                || hasSendMethodForRequest(cl, openUnion);
    }

    private static boolean hasSendMethodForRequest(Class<?> cl, Class<?> requestClass) {
        if (cl == null || requestClass == null) return false;
        try {
            for (Method method : KavaReflector.declaredMethods(cl)) {
                String name = method.getName();
                if ("equals".equals(name) || "hashCode".equals(name) || "toString".equals(name)
                        || "wait".equals(name) || "notify".equals(name) || "notifyAll".equals(name)
                        || "cancel".equals(name)) continue;
                Class<?>[] params = method.getParameterTypes();
                if (params == null || (params.length != 1 && params.length != 2)) continue;
                if (params.length == 2 && params[1] != int.class && params[1] != Integer.class) continue;
                Class<?> first = params[0];
                if (first == null || first.isPrimitive() || first == String.class || first == Object.class) continue;
                if (!first.isAssignableFrom(requestClass) && !requestClass.isAssignableFrom(first)) continue;
                Class<?> rt = method.getReturnType();
                if (rt == boolean.class || rt == Boolean.class || rt == int.class
                        || rt == Integer.class || rt == void.class) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static boolean hasQueueLikeDispatchMethod(Class<?> cl) {
        if (cl == null) return false;
        try {
            for (Method method : KavaReflector.declaredMethods(cl)) {
                String name = method.getName();
                if (!"dispatch".equals(name) && !"add".equals(name) && !"send".equals(name)
                        && !"g".equals(name) && !"h".equals(name)
                        && !"i".equals(name) && !"j".equals(name)) continue;
                Class<?>[] params = method.getParameterTypes();
                if (params == null || (params.length != 1 && params.length != 2)) continue;
                if (params.length == 2 && params[1] != int.class && params[1] != Integer.class) continue;
                Class<?> first = params[0];
                if (first == null || first.isPrimitive() || first == String.class || first == Object.class) continue;
                if (!isNetworkRequestType(first)
                        && !"com.tencent.mm.modelbase.n1".equals(first.getName())) continue;
                Class<?> rt = method.getReturnType();
                if (rt == boolean.class || rt == Boolean.class || rt == int.class
                        || rt == Integer.class || rt == void.class) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static void collectKnown(List<Class<?>> candidates, ClassLoader classLoader) {
        String[] names = {
                "com.tencent.mm.modelbase.s1",
                "com.tencent.mm.modelbase.t1",
                "tk0.j1",
                "gp0.j1",
                "com.tencent.mm.modelbase.r1",
                "com.tencent.mm.kernel.h",
                "com.tencent.mm.kernel.g",
                "com.tencent.mm.model.bh",
                "com.tencent.mm.model.ak",
                "com.tencent.mm.model.az"
        };
        for (String name : names) {
            try {
                Class<?> cl = KavaReflector.loadClass(name, classLoader);
                if (cl != null && !candidates.contains(cl)) candidates.add(cl);
            } catch (Throwable ignored) {
            }
        }
    }

    static void collectByAnchors(DexKitBridge dexKit, ClassLoader classLoader, List<Class<?>> candidates) {
        String[][] anchors = {
                {"MicroMsg.NetSceneQueue"},
                {"NetSceneQueue"},
                {"doSceneImp start"},
                {"doSceneImp mmcgi"},
                {"On doscene  mmcgi"},
                {"doscene mmcgi Failed"},
                {"waitingQueue_size"},
                {"MicroMsg.MMKernel"},
                {"Kernel not initialized by MMApplication"},
                {"Initialize kernel, create whole WeChat world"},
                {"mCoreNetwork not initialized"},
                {"MMKernel.CoreNetwork"},
                {"MicroMsg.CoreNetwork"},
                {"doSceneImp err"},
                {"dispatcher is null"}
        };
        for (String[] anchor : anchors) {
            try {
                FindClass fc = new FindClass();
                ClassMatcher cm = new ClassMatcher();
                cm.usingStrings(Arrays.asList(anchor));
                fc.matcher(cm);
                List<ClassData> classes = dexKit.findClass(fc);
                int max = Math.min(classes.size(), 30);
                for (int i = 0; i < max; i++) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(classes.get(i).getName(), classLoader);
                        if (cl != null && !candidates.contains(cl)) candidates.add(cl);
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    static boolean logResolution(Class<?> netQueueClass, int candidates, Class<?> receive,
                                 Class<?> receiveUnion, Class<?> open, Class<?> openUnion,
                                 boolean verbose) {
        boolean resolved = netQueueClass != null
                && isVerifiedQueueClassCandidate(netQueueClass, receive, receiveUnion, open, openUnion);
        DexFinderLog.detail(verbose, "网络队列类: " +
                (netQueueClass != null ? netQueueClass.getName() : "null")
                + " candidates=" + candidates);
        h.Hchat.utils.HLog.i("[Hchat:DexFinder]" + " 网络队列解析: class="
                + (netQueueClass != null ? netQueueClass.getName() : "null")
                + " candidates=" + candidates
                + " resolved=" + resolved
                + " receive=" + (receive != null)
                + " receiveUnion=" + (receiveUnion != null)
                + " open=" + (open != null)
                + " openUnion=" + (openUnion != null));
        return resolved;
    }
}
