package com.grx.exclusive.shizuku;

import android.os.RemoteException;
import com.grx.exclusive.ipc.IResolutionService;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Shizuku UserService. Accepts a strict operation allowlist, never arbitrary shell text. */
public final class ResolutionUserService extends IResolutionService.Stub {
    private static final Pattern SIZE = Pattern.compile("^[0-9]{3,5}x[0-9]{3,5}$");
    private static final Pattern DENSITY = Pattern.compile("^[0-9]{2,4}$");

    @Override
    public String execute(String operation, String value) throws RemoteException {
        if (operation == null) return "ERROR: missing operation";
        String[] args;
        switch (operation) {
            case "size_query":
                args = new String[]{"/system/bin/wm", "size"};
                break;
            case "density_query":
                args = new String[]{"/system/bin/wm", "density"};
                break;
            case "size_reset":
                args = new String[]{"/system/bin/wm", "size", "reset"};
                break;
            case "density_reset":
                args = new String[]{"/system/bin/wm", "density", "reset"};
                break;
            case "size":
                if (value == null || !SIZE.matcher(value).matches()) return "ERROR: invalid size";
                args = new String[]{"/system/bin/wm", "size", value};
                break;
            case "density":
                if (value == null || !DENSITY.matcher(value).matches()) return "ERROR: invalid density";
                args = new String[]{"/system/bin/wm", "density", value};
                break;
            default:
                return "ERROR: operation not allowed";
        }

        Process process = null;
        try {
            process = new ProcessBuilder(args).redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null && output.length() < 6000) {
                    output.append(line).append('\n');
                }
            }
            if (!process.waitFor(8, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "ERROR: command timeout";
            }
            return "EXIT=" + process.exitValue() + "\n" + output;
        } catch (Exception error) {
            if (process != null) process.destroyForcibly();
            return "ERROR: " + error.getClass().getSimpleName() + ": " + error.getMessage();
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
