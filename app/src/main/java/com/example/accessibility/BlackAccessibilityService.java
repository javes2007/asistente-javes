package com.example.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.lang.ref.WeakReference;
import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Queue;

/**
 * Servicio de accesibilidad offline para navegar (atras, inicio, notificaciones)
 * y pulsar elementos en pantalla buscando nodos por texto o descripcion.
 */
public class BlackAccessibilityService extends AccessibilityService {

    private static final String TAG = "BlackA11yService";
    private static WeakReference<BlackAccessibilityService> instanceRef =
            new WeakReference<>(null);

    public static BlackAccessibilityService getInstance() {
        return instanceRef.get();
    }

    public static boolean isServiceActive(Context context) {
        if (getInstance() != null) {
            return true;
        }
        if (context == null) {
            return false;
        }
        try {
            int enabled = Settings.Secure.getInt(
                    context.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0
            );
            if (enabled != 1) {
                return false;
            }
            String settingValue = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (TextUtils.isEmpty(settingValue)) {
                return false;
            }
            ComponentName expected = new ComponentName(context, BlackAccessibilityService.class);
            String flattened = expected.flattenToString();
            String shortFlattened = expected.flattenToShortString();
            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(settingValue);
            while (splitter.hasNext()) {
                String service = splitter.next();
                if (service.equalsIgnoreCase(flattened) || service.equalsIgnoreCase(shortFlattened)) {
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error consultando estado de accesibilidad", e);
        }
        return false;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instanceRef = new WeakReference<>(this);
        Log.i(TAG, "BlackAccessibilityService conectado.");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Sin procesamiento continuo en segundo plano para ahorrar bateria en Helio G37.
    }

    @Override
    public void onInterrupt() {
        Log.w(TAG, "BlackAccessibilityService interrumpido.");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instanceRef.clear();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instanceRef.clear();
        super.onDestroy();
    }

    public boolean navigateBack() {
        try {
            return performGlobalAction(GLOBAL_ACTION_BACK);
        } catch (Exception e) {
            Log.e(TAG, "Error ejecutando GLOBAL_ACTION_BACK", e);
            return false;
        }
    }

    public boolean navigateHome() {
        try {
            return performGlobalAction(GLOBAL_ACTION_HOME);
        } catch (Exception e) {
            Log.e(TAG, "Error ejecutando GLOBAL_ACTION_HOME", e);
            return false;
        }
    }

    public boolean openNotifications() {
        try {
            return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
        } catch (Exception e) {
            Log.e(TAG, "Error ejecutando GLOBAL_ACTION_NOTIFICATIONS", e);
            return false;
        }
    }

    public boolean tapByText(String rawTarget) {
        String target = normalize(rawTarget);
        if (target.isEmpty()) {
            return false;
        }

        List<AccessibilityNodeInfo> roots = collectRootWindows();
        if (roots.isEmpty()) {
            return false;
        }

        AccessibilityNodeInfo partialMatch = null;
        for (AccessibilityNodeInfo root : roots) {
            AccessibilityNodeInfo exact = findNode(root, target, true);
            if (exact != null) {
                return clickNodeOrClickableAncestor(exact);
            }
            if (partialMatch == null) {
                partialMatch = findNode(root, target, false);
            }
        }

        if (partialMatch != null) {
            return clickNodeOrClickableAncestor(partialMatch);
        }
        return false;
    }

    private List<AccessibilityNodeInfo> collectRootWindows() {
        List<AccessibilityNodeInfo> roots = new ArrayList<>();
        try {
            AccessibilityNodeInfo active = getRootInActiveWindow();
            if (active != null) {
                roots.add(active);
            }
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo window : windows) {
                    if (window != null) {
                        AccessibilityNodeInfo root = window.getRoot();
                        if (root != null && !roots.contains(root)) {
                            roots.add(root);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error obteniendo ventanas de accesibilidad", e);
        }
        return roots;
    }

    private AccessibilityNodeInfo findNode(
            AccessibilityNodeInfo root,
            String normalizedTarget,
            boolean exactMatchOnly
    ) {
        if (root == null) return null;

        Queue<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);

        while (!queue.isEmpty()) {
            AccessibilityNodeInfo current = queue.poll();
            if (current == null) continue;

            if (current.isVisibleToUser() && matchesNodeText(current, normalizedTarget, exactMatchOnly)) {
                return current;
            }

            int childCount = current.getChildCount();
            for (int i = 0; i < childCount; i++) {
                AccessibilityNodeInfo child = current.getChild(i);
                if (child != null) {
                    queue.add(child);
                }
            }
        }
        return null;
    }

    private boolean matchesNodeText(
            AccessibilityNodeInfo node,
            String normalizedTarget,
            boolean exactMatchOnly
    ) {
        CharSequence text = node.getText();
        CharSequence desc = node.getContentDescription();

        String normText = text == null ? "" : normalize(text.toString());
        String normDesc = desc == null ? "" : normalize(desc.toString());

        if (exactMatchOnly) {
            return normText.equals(normalizedTarget) || normDesc.equals(normalizedTarget);
        }
        return (!normText.isEmpty() && normText.contains(normalizedTarget))
                || (!normDesc.isEmpty() && normDesc.contains(normalizedTarget));
    }

    private boolean clickNodeOrClickableAncestor(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo cursor = node;
        int depth = 0;
        while (cursor != null && depth < 8) {
            if (cursor.isClickable() && cursor.isEnabled()) {
                return cursor.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
            cursor = cursor.getParent();
            depth++;
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private static String normalize(String input) {
        if (input == null) return "";
        String lower = input.toLowerCase(Locale.ROOT).trim();
        String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("\\s+", " ");
    }
}
