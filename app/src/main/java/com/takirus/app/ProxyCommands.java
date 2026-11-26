package com.takirus.app;

import android.content.Context;

import com.takirus.common.commands.CommandBus;
import com.takirus.common.proxy.ProxyEntry;
import com.takirus.common.proxy.ProxySettings;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Locale;

/**
 * Proxy management from the chat: status, add by link, delete by number.
 *
 * Registered as a raw handler because proxy links contain case-sensitive secrets;
 * the command head is still matched case-insensitively.
 */
public class ProxyCommands implements CommandBus.RawHandler {

    /** Telegram DC addresses used to see whether direct access works at all. */
    private static final String[] DIRECT_HOSTS = {
            "149.154.167.50", "149.154.175.50", "91.108.56.130"
    };
    private static final int DIRECT_TIMEOUT_MS = 1200;

    private final Context context;

    public ProxyCommands(Context context) {
        this.context = context;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String text = raw.trim();
        while (text.startsWith("/")) text = text.substring(1).trim();
        String head = text.toLowerCase(Locale.US);

        if ("proxy".equals(head) || "get proxy".equals(head)) {
            sendStatus(responder);
            return true;
        }

        if ("proxy on".equals(head)) {
            ProxySettings.setEnabled(true);
            reply(responder, "прокси: включён");
            return true;
        }

        if ("proxy off".equals(head)) {
            disableWithCheck(responder);
            return true;
        }

        if (head.startsWith("proxy auto ") || head.startsWith("autoswitch ")) {
            String arg = head.startsWith("proxy auto ")
                    ? text.substring("proxy auto ".length()).trim()
                    : text.substring("autoswitch ".length()).trim();
            if ("on".equalsIgnoreCase(arg)) ProxySettings.setAutoSwitch(true);
            else if ("off".equalsIgnoreCase(arg)) ProxySettings.setAutoSwitch(false);
            else {
                try {
                    ProxySettings.setAutoSwitchSeconds(Integer.parseInt(arg));
                } catch (Exception e) {
                    reply(responder, "укажите /proxy auto on|off или секунды (5…3600)");
                    return true;
                }
            }
            reply(responder, "автопереключение: " + (ProxySettings.isAutoSwitch() ? "включено" : "выключено")
                    + ", " + ProxySettings.getAutoSwitchSeconds() + " с");
            return true;
        }

        if (head.startsWith("add proxy ")) {
            addProxy(text.substring("add proxy ".length()).trim(), responder);
            return true;
        }

        if (head.startsWith("del proxy ") || head.startsWith("delete proxy ")
                || head.startsWith("remove proxy ")) {
            String arg = head.startsWith("del proxy ") ? text.substring("del proxy ".length())
                    : head.startsWith("delete proxy ") ? text.substring("delete proxy ".length())
                    : text.substring("remove proxy ".length());
            deleteProxy(arg.trim(), responder);
            return true;
        }

        return false;
    }

    private void addProxy(String link, CommandBus.Responder responder) {
        if (link.isEmpty()) {
            reply(responder, "укажите ссылку: /add proxy https://t.me/proxy?server=...&port=443&secret=...");
            return;
        }

        boolean ok = ProxySettings.applyLink(link);
        if (!ok) {
            reply(responder, "не удалось разобрать ссылку.\n"
                    + "Поддерживаются t.me/proxy, tg://proxy, socks5://host:port и http://host:port");
            return;
        }

        ProxyEntry entry = ProxySettings.getActive();
        reply(responder, "прокси добавлен: " + (entry == null ? "?" : entry.title())
                + "\nсделан активным, прокси включён");
    }

    private void deleteProxy(String arg, CommandBus.Responder responder) {
        int number;
        try {
            number = Integer.parseInt(arg.trim());
        } catch (Exception e) {
            reply(responder, "укажите номер из списка: /del proxy 2");
            return;
        }

        List<ProxyEntry> entries = ProxySettings.getEntries();
        if (number < 1 || number > entries.size()) {
            reply(responder, "нет прокси с номером " + number + " (всего " + entries.size() + ")");
            return;
        }

        ProxyEntry removed = entries.get(number - 1);
        boolean wasActive = removed.id != null && removed.id.equals(ProxySettings.getActiveId());
        ProxySettings.removeEntry(removed.id);

        String text = "удалён: " + removed.title() + "\nосталось: " + ProxySettings.getEntries().size();
        if (wasActive) {
            ProxyEntry active = ProxySettings.getActive();
            text += "\nактивным стал: " + (active == null ? "нет" : active.title());
        }
        reply(responder, text);
    }

    /**
     * Turning the proxy off without direct access would cut the only way to
     * control the phone, so check first and refuse when Telegram is unreachable.
     */
    private void disableWithCheck(final CommandBus.Responder responder) {
        if (!ProxySettings.isEnabled()) {
            reply(responder, "прокси уже выключен");
            return;
        }

        reply(responder, "проверяю доступ без прокси…");
        new Thread(new Runnable() {
            @Override public void run() {
                if (!directAccess()) {
                    reply(responder, "не отключаю прокси: серверы Telegram без прокси недоступны.\n"
                            + "Сначала убедитесь, что прямой доступ появился, и повторите /proxy off");
                    return;
                }
                ProxySettings.setEnabled(false);
                reply(responder, "прокси выключен: серверы Telegram доступны напрямую");
            }
        }, "takirus-proxy-off").start();
    }

    private void sendStatus(final CommandBus.Responder responder) {
        new Thread(new Runnable() {
            @Override public void run() {
                String report;
                try {
                    report = buildStatus();
                } catch (Exception e) {
                    report = "не удалось прочитать настройки прокси: " + e;
                }
                reply(responder, report);
            }
        }, "takirus-proxy-status").start();
    }

    private String buildStatus() {
        StringBuilder sb = new StringBuilder();
        boolean enabled = ProxySettings.isEnabled();
        sb.append("прокси: ").append(enabled ? "включён" : "выключен");

        if (!enabled) sb.append(" (трафик идёт напрямую)");
        sb.append("\nавтопереключение: ")
                .append(ProxySettings.isAutoSwitch()
                        ? "включено, " + ProxySettings.getAutoSwitchSeconds() + " с"
                        : "выключено");

        List<ProxyEntry> entries = ProxySettings.getEntries();
        sb.append("\nсписок прокси (").append(entries.size()).append("):");
        if (entries.isEmpty()) {
            sb.append("\n пусто — добавьте: /add proxy <ссылка>");
        } else {
            String activeId = ProxySettings.getActiveId();
            for (int i = 0; i < entries.size(); i++) {
                ProxyEntry entry = entries.get(i);
                sb.append("\n ").append(i + 1).append(") ")
                        .append(ProxyEntry.typeLabel(entry.type)).append(' ')
                        .append(entry.host).append(':').append(entry.port)
                        .append(" — ").append(pingText(entry));
                if (entry.id != null && entry.id.equals(activeId)) sb.append(", активен");
            }
        }

        sb.append("\nбез прокси: ").append(directAccess() ? "серверы Telegram доступны" : "доступа нет");
        return sb.toString();
    }

    private static String pingText(ProxyEntry entry) {
        if (entry.lastCheckedAt <= 0) return "не проверялся";
        if (Boolean.TRUE.equals(entry.lastOk)) return entry.lastPingMs + " мс";
        return "не отвечает";
    }

    /** A plain TCP connect is enough to tell whether direct access is blocked. */
    private static boolean directAccess() {
        for (String host : DIRECT_HOSTS) {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(host, 443), DIRECT_TIMEOUT_MS);
                return true;
            } catch (Exception ignored) {
                // try the next DC
            } finally {
                try { socket.close(); } catch (Exception ignored) { }
            }
        }
        return false;
    }

    private static void reply(CommandBus.Responder responder, String text) {
        if (responder != null) responder.sendText(text);
    }
}
