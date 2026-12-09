package com.takirus.wmotiondetector.motiondetector.commands;

import android.content.Context;

import java.io.File;


import java.util.List;
import java.util.Locale;

import com.takirus.common.FileLog;
import com.takirus.common.FileStructure;
import com.takirus.common.Helper;
import com.takirus.common.commands.CommandBus;
import com.takirus.wmotiondetector.R;
import com.takirus.wmotiondetector.Module;
import com.takirus.wmotiondetector.motiondetector.Common.RawPicture;
import com.takirus.wmotiondetector.motiondetector.Detector.CamearaProps;
import com.takirus.wmotiondetector.motiondetector.Detector.CameraPropHelper;
import com.takirus.wmotiondetector.motiondetector.Detector.GridMask;
import com.takirus.wmotiondetector.motiondetector.Detector.MaskOverlay;
import com.takirus.wmotiondetector.motiondetector.Detector.Torch;
import com.takirus.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;
import com.takirus.wmotiondetector.motiondetector.Mediator.MediatorMD;
import com.takirus.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Remote commands for the detector.
 *
 * Command texts are the same ones the previous generation used, so a user who
 * knows "set delta 12" does not have to relearn anything:
 *
 *   help | start | stop | turn | info
 *   get delta | set delta <n>
 *   get camera | set camera <n>
 *   get size   | set size <n>
 *   get angle  | set angle <n>
 *   photo
 *
 * Commands are case-insensitive and tolerate a leading "/" and extra spaces.
 * "get size" and "get angle" list every available value together with the
 * current one, so the reply itself answers "what can I set here?".
 *
 * Detection on/off only flips IS_ACTIVE: the module and its settings stay
 * alive, exactly as the local settings screen does.
 */
public class DetectorCommands implements CommandBus.Handler {

    private static final String HELP = com.takirus.common.commands.CommandHelp.TEXT;

    private final Context context;

    public DetectorCommands(Context c) {
        context = c;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = normalize(raw);
        if (command.isEmpty()) return false;

        if ("help".equals(command) || "?".equals(command)) {
            reply(responder, HELP);
            return true;
        }

        if ("start".equals(command)) {
            PreferencesHelper.SetIsActive(true);
            reply(responder, stateText());
            return true;
        }
        if ("stop".equals(command)) {
            PreferencesHelper.SetIsActive(false);
            reply(responder, stateText());
            return true;
        }
        if ("turn".equals(command)) {
            PreferencesHelper.SetIsActive(!PreferencesHelper.GetIsActive());
            reply(responder, stateText());
            return true;
        }
        if ("info".equals(command)) {
            reply(responder, info());
            return true;
        }

        if ("flash".equals(command)) command = "get flash";

        if ("get flash".equals(command)) {
            reply(responder, flashState());
            return true;
        }
        if ("flashon".equals(command) || "set flash on".equals(command)
                || "set flash true".equals(command) || "flash on".equals(command)) {
            return switchFlash(responder, true);
        }
        if ("flashoff".equals(command) || "set flash off".equals(command)
                || "set flash false".equals(command) || "flash off".equals(command)) {
            return switchFlash(responder, false);
        }

        // Analysis rate and photo interval: the two timing knobs of the detector.
        if ("frame".equals(command) || "save".equals(command) || "interval".equals(command)) {
            command = "get " + command;
        }

        if ("get frame".equals(command)) {
            reply(responder, "frame = " + PreferencesHelper.getFrameInterval()
                    + " мс (как часто сравниваются кадры)\nuse: /set frame 100..5000");
            return true;
        }
        if (command.startsWith("set frame ")) {
            Integer value = parseInt(command.substring("set frame ".length()));
            if (value == null) return replyInvalid(responder, "/set frame <100..5000>");
            PreferencesHelper.setFrameInterval(clamp(value, 100, 5000));
            reply(responder, "frame = " + PreferencesHelper.getFrameInterval() + " мс");
            return true;
        }

        if ("get save".equals(command) || "get interval".equals(command)) {
            reply(responder, "интервал между фото = " + PreferencesHelper.getMinSaveIntervalSec()
                    + " с (0 — отправлять каждое событие)\nuse: /set save 0..3600");
            return true;
        }
        if (command.startsWith("set save ") || command.startsWith("set interval ")) {
            String valueText = command.startsWith("set save ")
                    ? command.substring("set save ".length())
                    : command.substring("set interval ".length());
            Integer value = parseInt(valueText);
            if (value == null) return replyInvalid(responder, "/set save <0..3600>");
            PreferencesHelper.setMinSaveIntervalSec(clamp(value, 0, 3600));
            reply(responder, "интервал между фото = "
                    + PreferencesHelper.getMinSaveIntervalSec() + " с");
            return true;
        }

        // Economy mode: slower analysis, less heat and battery drain.
        if ("economy".equals(command) || "eco".equals(command)
                || "get economy".equals(command) || "get eco".equals(command)) {
            reply(responder, "экономичный режим: " + (PreferencesHelper.getEconomy() ? "вкл" : "выкл")
                    + "\nframe = " + PreferencesHelper.getEffectiveFrameInterval() + " мс"
                    + "\nuse: /economy on|off");
            return true;
        }
        if (command.startsWith("set economy ") || command.startsWith("economy ")
                || command.startsWith("set eco ") || command.startsWith("eco ")) {
            String value = command.startsWith("set economy ") ? command.substring("set economy ".length())
                    : command.startsWith("economy ") ? command.substring("economy ".length())
                    : command.startsWith("set eco ") ? command.substring("set eco ".length())
                    : command.substring("eco ".length());
            value = value.trim();
            boolean enabled;
            if ("on".equals(value) || "1".equals(value) || "true".equals(value)) enabled = true;
            else if ("off".equals(value) || "0".equals(value) || "false".equals(value)) enabled = false;
            else return replyInvalid(responder, "/economy on|off");

            PreferencesHelper.setEconomy(enabled);
            MediatorMD.OnCommandExcecuted("set economy");
            reply(responder, "экономичный режим: " + (enabled ? "вкл" : "выкл")
                    + "\nframe = " + PreferencesHelper.getEffectiveFrameInterval() + " мс");
            return true;
        }

        // Short aliases: the bot command menu cannot contain spaces.
        if ("log".equals(command)) {
            sendLogs(responder);
            return true;
        }
        if ("delta".equals(command) || "threshold".equals(command)
                || "camera".equals(command) || "size".equals(command) || "angle".equals(command)) {
            command = "get " + command;
        }

        if ("get delta".equals(command) || "get threshold".equals(command)) {
            reply(responder, "delta = " + PreferencesHelper.getDelta()
                    + "\nuse: /set delta <0..100>");
            return true;
        }
        if (command.startsWith("set delta ") || command.startsWith("set threshold ")) {
            String valueText = command.startsWith("set delta ")
                    ? command.substring("set delta ".length())
                    : command.substring("set threshold ".length());
            Integer value = parseInt(valueText);
            if (value == null) return replyInvalid(responder, "/set delta <number>");
            PreferencesHelper.setDelta(value);
            reply(responder, "delta = " + PreferencesHelper.getDelta());
            return true;
        }

        if ("get camera".equals(command)) {
            reply(responder, cameraList());
            return true;
        }
        if (command.startsWith("set camera ")) {
            Integer value = parseInt(command.substring("set camera ".length()));
            if (value == null) return replyInvalid(responder, "/set camera <index>");
            PreferencesHelper.setCameraIdx(Math.max(0, value));
            MediatorMD.OnCommandExcecuted("set camera");
            reply(responder, cameraList());
            return true;
        }

        if ("get size".equals(command)) {
            reply(responder, sizeList());
            return true;
        }
        if (command.startsWith("set size ")) {
            Integer value = parseInt(command.substring("set size ".length()));
            if (value == null) return replyInvalid(responder, "/set size <index>");
            PreferencesHelper.setCameraSizeIdx(Math.max(0, value));
            // Keep the cached list in sync so the answer describes the choice,
            // not the size the camera last produced.
            CameraPropHelper.setCachedCurrent(value);
            MediatorMD.OnCommandExcecuted("set size");
            reply(responder, sizeList());
            return true;
        }

        if ("get angle".equals(command)) {
            reply(responder, angleList());
            return true;
        }
        if (command.startsWith("set angle ")) {
            Integer value = parseInt(command.substring("set angle ".length()));
            if (value == null) return replyInvalid(responder, "/set angle <0|1|2|3>");
            PreferencesHelper.setCameraAngleIdx(angleIndex(value));
            reply(responder, angleList());
            return true;
        }

        if ("get log".equals(command)) {
            sendLogs(responder);
            return true;
        }

        if ("photo".equals(command)) {
            sendPhoto(responder, false);
            return true;
        }
        if ("photoflash".equals(command) || "flashphoto".equals(command)) {
            sendPhoto(responder, true);
            return true;
        }
        if ("photoboth".equals(command)) {
            sendPhotoBoth(responder);
            return true;
        }

        if ("autofocus".equals(command)) {
            reply(responder, "autofocus: " + (PreferencesHelper.getAutoFocus() ? "вкл" : "выкл")
                    + "\nфокусировка перед одиночным снимком (до 1,5 с)\n"
                    + "use: /autofocus on|off");
            return true;
        }
        if (command.startsWith("autofocus ")) {
            String value = command.substring("autofocus ".length()).trim();
            boolean enabled;
            if ("on".equals(value) || "1".equals(value) || "true".equals(value)) enabled = true;
            else if ("off".equals(value) || "0".equals(value) || "false".equals(value)) enabled = false;
            else return replyInvalid(responder, "/autofocus on|off");

            PreferencesHelper.setAutoFocus(enabled);
            reply(responder, "autofocus: " + (enabled ? "вкл" : "выкл"));
            return true;
        }

        if ("settle".equals(command)) {
            reply(responder, "settle: " + (PreferencesHelper.getSettle() ? "вкл" : "выкл")
                    + ", кадров пропускается: " + PreferencesHelper.getEffectiveSettleFrames()
                    + "\nuse: /settle on|off [1…10], /settle 3 — включить и пропускать 3 кадра");
            return true;
        }
        if (command.startsWith("settle ")) {
            String value = command.substring("settle ".length()).trim();
            boolean enabled = PreferencesHelper.getSettle();

            String[] parts = value.split("\\s+");
            if ("on".equals(parts[0]) || "1".equals(parts[0]) || "true".equals(parts[0])) enabled = true;
            else if ("off".equals(parts[0]) || "0".equals(parts[0]) || "false".equals(parts[0])) enabled = false;
            else {
                Integer frames = parseInt(parts[0]);
                if (frames == null) return replyInvalid(responder, "/settle on|off [1…10]");
                PreferencesHelper.setSettleFrames(frames);
                enabled = true;
            }

            if (parts.length > 1) {
                Integer frames = parseInt(parts[1]);
                if (frames == null) return replyInvalid(responder, "/settle on|off [1…10]");
                PreferencesHelper.setSettleFrames(frames);
            }

            PreferencesHelper.setSettle(enabled);
            reply(responder, "settle: " + (enabled ? "вкл" : "выкл")
                    + ", кадров пропускается: " + PreferencesHelper.getEffectiveSettleFrames());
            return true;
        }

        if ("camerafix".equals(command)) {
            reply(responder, "camerafix: " + (PreferencesHelper.getCameraFix() ? "вкл" : "выкл")
                    + "\nнейтральный баланс белого, 50 Гц, без цветового эффекта\n"
                    + "use: /camerafix on|off");
            return true;
        }
        if (command.startsWith("camerafix ")) {
            String value = command.substring("camerafix ".length()).trim();
            boolean enabled;
            if ("on".equals(value) || "1".equals(value) || "true".equals(value)) enabled = true;
            else if ("off".equals(value) || "0".equals(value) || "false".equals(value)) enabled = false;
            else return replyInvalid(responder, "/camerafix on|off");

            PreferencesHelper.setCameraFix(enabled);
            reply(responder, "camerafix: " + (enabled ? "вкл" : "выкл")
                    + "\nприменится при следующем открытии камеры");
            return true;
        }

        // Excluded areas: the answer is always a picture with the mask painted on,
        // because "what did I exclude" is much easier to see than to read.
        if ("mask".equals(command)) {
            sendMaskedPhoto(responder, "сетка 10×10");
            return true;
        }
        if ("exclude".equals(command) || "exclude list".equals(command)) {
            reply(responder, maskList());
            sendMaskedPhoto(responder, "маска");
            return true;
        }
        if (command.startsWith("exclude add ")) {
            return excludeAdd(command.substring("exclude add ".length()).trim(), responder);
        }
        if (command.startsWith("exclude remove ")) {
            return excludeRemove(command.substring("exclude remove ".length()).trim(), responder);
        }
        if ("exclude clear".equals(command)) {
            GridMask.clear();
            reply(responder, "маска очищена: отслеживается весь кадр");
            sendMaskedPhoto(responder, "маска");
            return true;
        }

        return false;
    }

    /** "exclude add 0,0 3,5": two corners of a rectangle in grid cells. */
    private boolean excludeAdd(String rest, CommandBus.Responder responder) {
        String[] parts = rest.split("\\s+");
        if (parts.length < 2) {
            reply(responder, "формат: exclude add 0,0 3,5 (столбец,строка двух углов)");
            return true;
        }

        int[] a = parseCell(parts[0]);
        int[] b = parseCell(parts[1]);
        if (a == null || b == null) {
            reply(responder, "координаты вне сетки 0..9. формат: exclude add 0,0 3,5");
            return true;
        }

        int number = GridMask.add(a[0], a[1], b[0], b[1]);
        GridMask.Rect rect = GridMask.getRects().get(number - 1);
        reply(responder, "добавлено #" + number + ": " + rect.text());
        sendMaskedPhoto(responder, "маска");
        return true;
    }

    private boolean excludeRemove(String rest, CommandBus.Responder responder) {
        Integer number = parseInt(rest);
        if (number == null || !GridMask.remove(number)) {
            reply(responder, "нет области с таким номером. exclude list — список");
            return true;
        }
        reply(responder, "удалено #" + number);
        sendMaskedPhoto(responder, "маска");
        return true;
    }

    /** "3,7" to {x, y} clamped to 0..9, or null when it is not a cell. */
    private static int[] parseCell(String value) {
        String[] parts = value.split(",");
        if (parts.length != 2) return null;
        try {
            int x = Integer.parseInt(parts[0].trim());
            int y = Integer.parseInt(parts[1].trim());
            if (x < 0 || x > 9 || y < 0 || y > 9) return null;
            return new int[]{x, y};
        } catch (Exception e) {
            return null;
        }
    }

    private String maskList() {
        java.util.List<GridMask.Rect> rects = GridMask.getRects();
        if (rects.isEmpty()) return "маска пуста: отслеживается весь кадр";

        StringBuilder sb = new StringBuilder("маска (").append(rects.size()).append("):");
        for (int i = 0; i < rects.size(); i++) {
            sb.append("\n").append(i + 1).append(") ").append(rects.get(i).text());
        }
        sb.append("\n\nadd /mask — кадр с маской, exclude clear — очистить");
        return sb.toString();
    }

    private boolean replyInvalid(CommandBus.Responder responder, String usage) {
        reply(responder, "usage: " + usage);
        return true;
    }

    private void reply(CommandBus.Responder responder, String text) {
        if (responder != null) responder.sendText(text);
    }

    /** Trims, drops the leading slash and lowercases: SToP, /stop and STOP all work. */
    private static String normalize(String raw) {
        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ");
        return command.toLowerCase(Locale.US);
    }

    /** "Фонарик включён" or an honest explanation why the light cannot be used. */
    private String flashState() {
        if (!Torch.isSupported(context)) {
            return "фонарик недоступен: у камеры нет вспышки";
        }
        return "фонарик " + (PreferencesHelper.getFlashOn() ? "включён" : "выключен")
                + "\nuse: /set flash on | off (aliases /flashon, /flashoff)";
    }

    private boolean switchFlash(CommandBus.Responder responder, boolean on) {
        if (!Torch.isSupported(context)) {
            reply(responder, "фонарик недоступен: у камеры нет вспышки");
            return true;
        }
        boolean ok = Torch.setEnabled(context, on);
        if (!ok) {
            reply(responder, "не удалось переключить фонарик: камера занята другой программой");
            return true;
        }
        reply(responder, on ? "фонарик включён" : "фонарик выключен");
        return true;
    }

    private String stateText() {
        return "detection: " + context.getString(PreferencesHelper.GetIsActive()
                ? R.string.wmd_state_running
                : R.string.wmd_state_stopped);
    }

    private String info() {
        StringBuilder sb = new StringBuilder();
        sb.append(Helper.GetMessageHeader(context.getString(R.string.wmd_module_name), Module._MODULE_CODE));
        sb.append("\n\n").append(stateText());
        sb.append("\ndelta = ").append(PreferencesHelper.getDelta());
        sb.append("\nframe = ").append(PreferencesHelper.getEffectiveFrameInterval()).append(" мс");
        if (PreferencesHelper.getEconomy()) sb.append(" (экономичный режим)");
        sb.append("\ncamerafix = ").append(PreferencesHelper.getCameraFix() ? "вкл" : "выкл");
        sb.append("\nautofocus = ").append(PreferencesHelper.getAutoFocus() ? "вкл" : "выкл");
        sb.append("\nsettle = ").append(PreferencesHelper.getSettle() ? "вкл" : "выкл")
                .append(" (").append(PreferencesHelper.getEffectiveSettleFrames()).append(" кадров)");
        sb.append("\nsave = ").append(PreferencesHelper.getMinSaveIntervalSec()).append(" с");
        sb.append("\ncamera = ").append(cameraValue());
        sb.append("\nsize = ").append(sizeValue());
        sb.append("\nangle = ").append(angleValue());
        return sb.toString();
    }

    private String cameraList() {
        CamearaProps props = CameraPropHelper.getPropsCamera();
        int current = clamp(PreferencesHelper.getCameraIdx(), 0, Math.max(0, props.values.size() - 1));
        StringBuilder sb = new StringBuilder();
        sb.append("camera = ").append(current);
        if (current < props.values.size()) sb.append(" (").append(props.values.get(current)).append(")");
        sb.append("\navailable:");
        for (int i = 0; i < props.values.size(); i++) {
            sb.append("\n ").append(i).append(" — ").append(props.values.get(i));
        }
        sb.append("\nuse: set camera <index>");
        return sb.toString();
    }

    /** Live camera parameters when it is open, otherwise the last known list. */
    private CamearaProps sizeProps() {
        CamearaProps props = MediatorMD.GetCameraProps("size");
        if (props == null || props.values == null || props.values.isEmpty()) {
            props = CameraPropHelper.getCachedCameraSize();
        }
        if (props.values == null || props.values.isEmpty()) {
            // Nothing cached yet: read the parameters directly, they do not change
            // while the camera is released.
            props = CameraPropHelper.readSizesNow(PreferencesHelper.getCameraIdx());
        }
        return props;
    }

    private String sizeList() {
        CamearaProps props = sizeProps();
        int current = PreferencesHelper.getCameraSizeIdx();
        StringBuilder sb = new StringBuilder();
        sb.append("size = ").append(current);

        if (props == null || props.values == null || props.values.isEmpty()) {
            sb.append("\nthe camera has not been read yet, so the sizes are unknown.");
            sb.append("\nrun detection once (start), then the list stays available even when stopped");
            return sb.toString();
        }

        // The answer describes what was chosen; props.current is where the camera
        // happens to be right now and is stale while it is released.
        int idx = clamp(current, 0, props.values.size() - 1);
        sb.append(" (").append(props.values.get(idx)).append(")");
        sb.append("\navailable:");
        for (int i = 0; i < props.values.size(); i++) {
            sb.append("\n ").append(i).append(" — ").append(props.values.get(i));
        }
        sb.append("\nuse: set size <index>");
        return sb.toString();
    }

    private String angleList() {
        CamearaProps props = CameraPropHelper.getPropsCameraAngle();
        int current = clamp(PreferencesHelper.getCameraAngleIdx(), 0, Math.max(0, props.values.size() - 1));
        StringBuilder sb = new StringBuilder();
        sb.append("angle = ").append(current).append(" (").append(CameraPropHelper.getAngle(current)).append("°)");
        sb.append("\navailable:");
        for (int i = 0; i < props.values.size(); i++) {
            sb.append("\n ").append(i).append(" — ").append(props.values.get(i)).append("°");
        }
        sb.append("\nuse: set angle <index> (degrees are accepted too: 0, 90, 180, 270)");
        return sb.toString();
    }

    private String cameraValue() {
        CamearaProps props = CameraPropHelper.getPropsCamera();
        int current = clamp(PreferencesHelper.getCameraIdx(), 0, Math.max(0, props.values.size() - 1));
        return current < props.values.size()
                ? current + " (" + props.values.get(current) + ")"
                : String.valueOf(current);
    }

    private String sizeValue() {
        return describe(sizeProps(), String.valueOf(PreferencesHelper.getCameraSizeIdx()));
    }

    private String angleValue() {
        int idx = PreferencesHelper.getCameraAngleIdx();
        return idx + " (" + CameraPropHelper.getAngle(idx) + "°)";
    }

    private String describe(CamearaProps props, String fallback) {
        try {
            if (props != null && props.values != null && !props.values.isEmpty()) {
                int current = clamp(props.current, 0, props.values.size() - 1);
                return props.current + " (" + props.values.get(current) + ")";
            }
        } catch (Exception ignored) { }
        return fallback;
    }

    /**
     * Asks the detector for a frame. With detection off the camera is opened for
     * this one shot and released afterwards, so the command works either way.
     */
    /** Callback for one captured frame. */
    private interface FrameSink {
        void onFrame(byte[] jpg);
        void onError(String reason);
    }

    /**
     * Captures a single frame, optionally with the torch on.
     *
     * With flash the light is switched on first and restored afterwards: if the
     * user had it on for detection it stays on, if not it goes off again as soon
     * as the frame is captured, including the timeout and error paths.
     */
    private void captureFrame(final boolean flash, final FrameSink sink) {
        final boolean wasOn = PreferencesHelper.getFlashOn();
        final boolean restoreFlash = flash && !wasOn;

        if (flash) Torch.setEnabled(context, true);

        final RawPicture[] holder = new RawPicture[1];
        final java.util.concurrent.atomic.AtomicBoolean answered =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

        IGetRawPictureCallback callback = new IGetRawPictureCallback() {
            @Override
            public void OnGetRawPicture() {
                if (!answered.compareAndSet(false, true)) return;
                handler.removeCallbacksAndMessages(null);

                try {
                    RawPicture picture = holder[0];
                    byte[] jpg = picture == null ? null : picture.getJpg();
                    if (jpg == null || jpg.length == 0) {
                        sink.onError("no frame available");
                        return;
                    }
                    sink.onFrame(jpg);
                } finally {
                    if (restoreFlash) Torch.setEnabled(context, false);
                }
            }
        };

        holder[0] = new RawPicture(callback);

        // The lamp needs a moment to reach full brightness, otherwise the frame is
        // taken before the scene is lit.
        if (flash) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { MediatorMD.CaptureOnce(holder[0]); }
            }, 400L);
        } else {
            MediatorMD.CaptureOnce(holder[0]);
        }

        // The camera may be released or busy; do not leave the chat without an answer.
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (answered.compareAndSet(false, true)) {
                    if (restoreFlash) Torch.setEnabled(context, false);
                    sink.onError("camera did not produce a frame");
                }
            }
        }, 8000);
    }

    /** Plain photo, as before. */
    private void sendPhoto(final CommandBus.Responder responder, final boolean flash) {
        captureFrame(flash, new FrameSink() {
            @Override public void onFrame(byte[] jpg) {
                if (responder != null) responder.sendPhoto(jpg, Helper.getNowDT());
            }

            @Override public void onError(String reason) {
                reply(responder, reason);
            }
        });
    }

    /**
     * Two photos in a row: the back camera first, then the front one.
     *
     * The cameras cannot be open at the same time on most phones, so detection is
     * paused while the pair is taken and restored afterwards.
     */
    private void sendPhotoBoth(final CommandBus.Responder responder) {
        final boolean wasActive = PreferencesHelper.GetIsActive();
        final int originalCam = PreferencesHelper.getCameraIdx();
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

        if (wasActive) {
            PreferencesHelper.SetIsActive(false);
            MediatorMD.OnCommandExcecuted("stop");
        }
        reply(responder, "делаю снимки с двух камер…");

        handler.postDelayed(new Runnable() {
            @Override public void run() {
                captureBothStep(0, responder, originalCam, wasActive, handler);
            }
        }, wasActive ? 1500L : 200L);
    }

    private void captureBothStep(final int cam, final CommandBus.Responder responder,
                                 final int originalCam, final boolean wasActive,
                                 final android.os.Handler handler) {
        PreferencesHelper.setCameraIdx(cam);
        final String label = cam == 0 ? "задняя" : "передняя";

        captureFrame(false, new FrameSink() {
            @Override public void onFrame(byte[] jpg) {
                if (responder != null) {
                    responder.sendPhoto(jpg, Helper.getNowDT() + " · " + label + " камера");
                }
                next();
            }

            @Override public void onError(String reason) {
                reply(responder, label + " камера: " + reason);
                next();
            }

            private void next() {
                if (cam == 0) {
                    handler.postDelayed(new Runnable() {
                        @Override public void run() {
                            captureBothStep(1, responder, originalCam, wasActive, handler);
                        }
                    }, 2500L);
                } else {
                    finishPhotoBoth(originalCam, wasActive);
                }
            }
        });
    }

    private void finishPhotoBoth(int originalCam, boolean wasActive) {
        PreferencesHelper.setCameraIdx(originalCam);
        if (wasActive) {
            PreferencesHelper.SetIsActive(true);
            MediatorMD.OnCommandExcecuted("start");
        }
    }

    /** The same frame with the grid, its numbers and the excluded cells painted on. */
    private void sendMaskedPhoto(final CommandBus.Responder responder, final String caption) {
        captureFrame(false, new FrameSink() {
            @Override public void onFrame(byte[] jpg) {
                if (responder == null) return;
                byte[] painted = MaskOverlay.draw(jpg, GridMask.getRects());
                responder.sendPhoto(painted, caption + "\n" + MaskOverlay.summary(GridMask.getRects()));
            }

            @Override public void onError(String reason) {
                reply(responder, reason);
            }
        });
    }
    /**
     * Sends the log files as attachments: a tail in the chat is hard to read,
     * while the whole file can be inspected on a computer.
     */
    private void sendLogs(CommandBus.Responder responder) {
        if (responder == null) return;

        FileLog.append("motion.log", Helper.getNowDT() + " wmd get log requested\n");
        com.takirus.common.LogCleanup.runCache(context);

        String stamp = Helper.getNowDT();
        boolean sent = false;

        File logDir = new File(FileStructure.getLogDir());
        File motion = new File(logDir, "motion.log");
        File motionOld = new File(logDir, "motion.log.1");
        if (motion.exists()) { responder.sendFile(copyForSending(motion), "motion.log — " + stamp); sent = true; }
        if (motionOld.exists()) { responder.sendFile(copyForSending(motionOld), "motion.log.1 — " + stamp); sent = true; }

        File workDir = new File(FileStructure.getWorkFilesDir(context));
        File logback = new File(workDir, "takirus.log");
        File legacy = new File(workDir, "d2s.log.txt");
        if (!logback.exists() && legacy.exists()) {
            // Upgrade path: the previous releases wrote the logback file under the old name.
            legacy.renameTo(logback);
        }
        if (logback.exists()) { responder.sendFile(copyForSending(logback), "takirus.log — " + stamp); sent = true; }

        File tdlibDir = new File(context.getFilesDir(), "tdlib");
        File[] tdlibFiles = tdlibDir.listFiles();
        StringBuilder tdlibReport = new StringBuilder("get log tdlib dir: ");
        if (tdlibFiles == null || tdlibFiles.length == 0) {
            tdlibReport.append("empty or missing");
        } else {
            for (File file : tdlibFiles) {
                tdlibReport.append(file.getName()).append('=').append(file.length()).append("b ");
            }
        }
        FileLog.append("motion.log", Helper.getNowDT() + " wmd " + tdlibReport + "\n");

        if (tdlibFiles != null) {
            java.util.Arrays.sort(tdlibFiles, new java.util.Comparator<File>() {
                @Override public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
            });
            for (File file : tdlibFiles) {
                if (!file.isFile()) continue;
                if (!file.getName().startsWith("tdlib.log")) continue;
                if (file.length() == 0) {
                    FileLog.append("motion.log", Helper.getNowDT()
                            + " wmd get log: skipping empty " + file.getName() + "\n");
                    continue;
                }
                // TDLib rotates this file while the message is being prepared: copy it
                // first, otherwise the upload races with the rename and silently fails.
                responder.sendFile(copyForSending(file), file.getName() + " — " + stamp);
                sent = true;
            }
        }

        if (!sent) responder.sendText("log files are empty");
    }

    /**
     * Copies a log to the cache before sending: TDLib and logback rotate their
     * files, and an upload that races with the rename can fail silently.
     */
    private String copyForSending(File source) {
        try {
            File dir = new File(context.getCacheDir(), "logs");
            if (!dir.exists() && !dir.mkdirs()) return source.getAbsolutePath();

            File target = new File(dir, System.currentTimeMillis() + "-" + source.getName());
            java.io.FileInputStream in = new java.io.FileInputStream(source);
            try {
                java.io.FileOutputStream out = new java.io.FileOutputStream(target);
                try {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
            return target.getAbsolutePath();
        } catch (Exception e) {
            FileLog.append("motion.log", Helper.getNowDT()
                    + " wmd get log: copy failed " + source.getName() + ": " + e + "\n");
            return source.getAbsolutePath();
        }
    }

    private static Integer parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** Accepts an index 0..3 or an angle in degrees. */
    private static int angleIndex(int value) {
        if (value == 90) return 1;
        if (value == 180) return 2;
        if (value == 270) return 3;
        return clamp(value, 0, 3);
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
