package com.example.commands.impl;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

import com.example.commands.Command;
import com.example.commands.CommandRegistry;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Comando "abre [app]": busca una aplicacion instalada mediante PackageManager y la lanza.
 */
public class OpenAppCommand implements Command {

    private static final String TAG = "OpenAppCommand";
    private static final Map<String, String> SPANISH_PHONETIC_ALIASES = createAliases();

    private static Map<String, String> createAliases() {
        Map<String, String> map = new HashMap<>();
        map.put("wasap", "whatsapp");
        map.put("guatsap", "whatsapp");
        map.put("watsap", "whatsapp");
        map.put("yutub", "youtube");
        map.put("feisbuk", "facebook");
        map.put("insta", "instagram");
        map.put("espotifai", "spotify");
        map.put("configuracion", "ajustes");
        map.put("config", "ajustes");
        map.put("settings", "ajustes");
        return map;
    }

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "abre la aplicacion",
                "abre la app",
                "abrir",
                "abre",
                "ejecuta",
                "inicia",
                "lanza"
        );
    }

    @Override
    public boolean acceptsArgument() {
        return true;
    }

    @Override
    public String execute(Context context, String argument) {
        String rawQuery = argument == null ? "" : argument.trim();
        String query = stripLeadingArticle(CommandRegistry.normalize(rawQuery));
        if (query.isEmpty()) {
            return "Dime qué aplicación quieres abrir.";
        }
        String aliasQuery = SPANISH_PHONETIC_ALIASES.getOrDefault(query, query);

        PackageManager pm = context.getPackageManager();
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> apps = pm.queryIntentActivities(launcherIntent, 0);
        if (apps == null || apps.isEmpty()) {
            return "No pude consultar las aplicaciones instaladas.";
        }

        ResolveInfo bestMatch = null;
        String bestLabel = "";
        int bestScore = Integer.MAX_VALUE;

        for (ResolveInfo info : apps) {
            if (info.activityInfo == null) continue;
            CharSequence labelSeq = info.loadLabel(pm);
            String displayLabel = labelSeq == null ? "" : labelSeq.toString().trim();
            String normLabel = CommandRegistry.normalize(displayLabel);
            if (normLabel.isEmpty()) continue;

            int score = scoreMatch(normLabel, query, aliasQuery);
            if (score < bestScore) {
                bestScore = score;
                bestMatch = info;
                bestLabel = displayLabel;
            }
        }

        if (bestMatch == null || bestScore > 3) {
            return "No encontré ninguna aplicación llamada " + rawQuery + ".";
        }

        String pkg = bestMatch.activityInfo.packageName;
        Intent launch = pm.getLaunchIntentForPackage(pkg);
        if (launch == null) {
            return "No se puede abrir " + bestLabel + ".";
        }

        try {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
            return "Abriendo " + bestLabel + ".";
        } catch (Exception e) {
            Log.e(TAG, "Error lanzando paquete: " + pkg, e);
            return "No pude abrir " + bestLabel + ".";
        }
    }

    private static String stripLeadingArticle(String normalized) {
        String[] articles = {"la ", "el ", "los ", "las "};
        for (String article : articles) {
            if (normalized.startsWith(article) && normalized.length() > article.length()) {
                return normalized.substring(article.length()).trim();
            }
        }
        return normalized;
    }

    static int scoreMatch(String normLabel, String query, String aliasQuery) {
        if (normLabel.equals(query) || normLabel.equals(aliasQuery)) {
            return 0;
        }
        if (normLabel.startsWith(query) || normLabel.startsWith(aliasQuery)) {
            return 1;
        }
        if (normLabel.contains(query) || normLabel.contains(aliasQuery)
                || (query.length() >= 4 && query.contains(normLabel))) {
            return 2;
        }
        int dist = Math.min(
                levenshtein(normLabel, query),
                levenshtein(normLabel, aliasQuery)
        );
        return dist <= 2 ? 3 : Integer.MAX_VALUE;
    }

    private static int levenshtein(String a, String b) {
        int n = a.length();
        int m = b.length();
        if (Math.abs(n - m) > 3) return Integer.MAX_VALUE;
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(
                        Math.min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost
                );
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }
}
