package com.example.minishizuku;

import android.content.AttributionSource;
import android.os.Build;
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
                        ProcessBuilder pb = new ProcessBuilder("sh", "-c", command);
                        pb.redirectErrorStream(true);
                        java.lang.Process process = pb.start();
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

        boolean called = false;
        for (Method m : provider.getClass().getMethods()) {
            if (!m.getName().equals("call")) continue;
            Class<?>[] pTypes = m.getParameterTypes();

            if (pTypes.length == 5 && pTypes[0].getName().equals("android.content.AttributionSource")
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AttributionSource source = new AttributionSource.Builder(Process.myUid())
                        .setPackageName("com.android.shell")
                        .build();
                m.invoke(provider, source, authority, "send_binder", null, bundle);
                called = true;
                break;
            } else if (pTypes.length == 5 && pTypes[0] == String.class) {
                m.invoke(provider, "com.android.shell", authority, "send_binder", null, bundle);
                called = true;
                break;
            } else if (pTypes.length == 4 && pTypes[0] == String.class) {
                m.invoke(provider, "com.android.shell", "send_binder", null, bundle);
                called = true;
                break;
            } else if (pTypes.length == 3 && pTypes[0] == String.class) {
                m.invoke(provider, "send_binder", null, bundle);
                called = true;
                break;
            }
        }

        if (!called) {
            throw new NoSuchMethodException("Could not find matching call(...) method on IContentProvider");
        }
    }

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
