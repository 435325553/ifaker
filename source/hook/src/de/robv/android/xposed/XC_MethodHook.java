package de.robv.android.xposed;
public abstract class XC_MethodHook {
    public static class Unhook {
        private Unhook() {}
        public void unhook() {}
        public XC_MethodHook getHookedMethod() { return null; }
    }
    public static class MethodHookParam {
        public Object thisObject;
        public Object[] args;
        private Object result;
        public Object getResult() { return result; }
        public void setResult(Object r) { result = r; }
    }
    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {}
    protected void afterHookedMethod(MethodHookParam param) throws Throwable {}
}