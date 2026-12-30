package com.example.minishizuku;

import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class ServerMain {

    public static void main(String[] args) {
        try {
            Looper.prepareMainLooper();
            bypassHiddenApiRestrictions();

            System.out.println("[MiniShizuku] Process started. Running as UID = " + Process.myUid());

            IShellService.Stub service = new IShellService.Stub() {
                @Override
                public String exec(String command) {
                    try {
                        java.lang.Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", command});
                        BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
                        StringBuilder output = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            output.append(line).append("\n");
                        }
                        process.waitFor();
                        return output.toString().trim();
                    } catch (Exception e) {
                        return "Execution error: " + e.getMessage();
                    }
                }

                @Override
                public int getUid() {
                    return Process.myUid();
                }

                @Override
                public void destroy() {
                    System.out.println("[MiniShizuku] Stopping server...");
                    System.exit(0);
                }
            };

            // Handshake: Send the binder to the running ContentProvider
            sendBinderToProvider(service);

            System.out.println("[MiniShizuku] Handshake OK. Entering event loop.");
            Looper.loop();

        } catch (Throwable t) {
            System.err.println("[MiniShizuku] Fatal initialization crash:");
            t.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static void sendBinderToProvider(IBinder binder) throws Exception {
        Object am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        String authority = "com.example.minishizuku.bridge";

        // Handle varying signatures of ActivityManager.getContentProviderExternal
        Method getContentProviderMethod = null;
        for (Method m : am.getClass().getDeclaredMethods()) {
            if (m.getName().equals("getContentProviderExternal")) {
                getContentProviderMethod = m;
                break;
            }
        }

        if (getContentProviderMethod == null) {
            throw new NoSuchMethodException("getContentProviderExternal not found");
        }

        Object holder = (getContentProviderMethod.getParameterCount() == 3)
                ? getContentProviderMethod.invoke(am, authority, 0, null)
                : getContentProviderMethod.invoke(am, authority, 0, null, null);

        if (holder == null) {
            throw new IllegalStateException("Failed to acquire ContentProviderHolder. Is app installed?");
        }

        Field providerField = holder.getClass().getDeclaredField("provider");
        providerField.setAccessible(true);
        Object provider = providerField.get(holder);

        Bundle bundle = new Bundle();
        bundle.putBinder("binder", binder);

        // Dynamically invoke IContentProvider.call(...) regardless of Android version parameters
        boolean called = false;
        for (Method m : provider.getClass().getDeclaredMethods()) {
            if (m.getName().equals("call")) {
                m.setAccessible(true);
                Class<?>[] pTypes = m.getParameterTypes();
                Object[] args = new Object[pTypes.length];
                
                // Populate arguments matching standard Android variants
                for (int i = 0; i < pTypes.length; i++) {
                    if (pTypes[i] == String.class) {
                        if (i == 0 && pTypes.length <= 4) args[i] = "send_binder";
                        else if (args[0] == null) args[i] = authority;
                        else args[i] = "send_binder";
                    } else if (pTypes[i] == Bundle.class) {
                        args[i] = bundle;
                    } else {
                        args[i] = null;
                    }
                }
                m.invoke(provider, args);
                called = true;
                break;
            }
        }

        if (!called) {
            throw new NoSuchMethodException("Could not find matching call(...) method on IContentProvider");
        }
    }

    // Android 9+ hides private framework APIs; this unlocks full reflection access
    private static void bypassHiddenApiRestrictions() {
        try {
            Method forName = Class.class.getDeclaredMethod("forName", String.class);
            Method getMethod = Class.class.getDeclaredMethod("getDeclaredMethod", String.class, Class[].class);
            Class<?> vmRuntime = (Class<?>) forName.invoke(null, "dalvik.system.VMRuntime");
            Method getRt = (Method) getMethod.invoke(vmRuntime, "getRuntime", null);
            Method setExempt = (Method) getMethod.invoke(vmRuntime, "setHiddenApiExemptions", new Class[]{String[].class});
            setExempt.invoke(getRt.invoke(null), (Object) new String[]{"L"});
        } catch (Throwable ignored) {}
    }
}
