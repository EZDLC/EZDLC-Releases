package ezdlc.util.render.shader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BcsShaderOptimizer {

    private static final Logger LOGGER = LoggerFactory.getLogger("ezdlc/BcsShaderOptimizer");
    private static final Pattern FUNC_START = Pattern.compile("^\\s*(int|float|vec2|vec3|vec4|bool)\\s+(\\w+)\\s*\\(\\s*int\\s+i\\s*\\)\\s*\\{\\s*$");
    private static final Pattern CASE_RETURN = Pattern.compile("case\\s+(\\d+)\\s*:\\s*return\\s+([^;]+);");
    private static final Pattern DEFAULT_RETURN = Pattern.compile("^\\s*return\\s+([^;]+);\\s*$");

    private BcsShaderOptimizer() {
    }

    public static String optimizeIfNeeded(String importName, String source) {
        if (importName == null || source == null) {
            return source;
        }
        String result = source;
        if (importName.endsWith("bcs_hud_anim.glsl") || importName.endsWith("bcs_hud.glsl")) {
            result = renamePresetLengthField(result);
        }
        if (importName.endsWith("bcs_hud_anim.glsl") && result.contains("switch (i)")) {
            try {
                String optimized = convertSwitchTables(result);
                if (optimized != null) {
                    result = optimized;
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to optimize bcs_hud_anim.glsl, keeping original", e);
            }
        }
        return result;
    }

    private static String renamePresetLengthField(String source) {
        if (!source.contains("length")) {
            return source;
        }
        String renamed = source.replaceAll("\\bfloat\\s+length\\b", "float animLength")
                .replaceAll("\\.length\\b(?!\\s*\\()", ".animLength");
        if (!renamed.equals(source)) {
            LOGGER.info("Patched BcsPreset.length -> animLength for AMD GLSL compatibility");
        }
        return renamed;
    }

    public static String convertSwitchTables(String source) {
        String[] lines = source.split("\\r?\\n", -1);
        StringBuilder out = new StringBuilder(source.length() / 2);
        int converted = 0;

        int idx = 0;
        while (idx < lines.length) {
            String line = lines[idx];
            Matcher startMatcher = FUNC_START.matcher(line);
            if (!startMatcher.matches()) {
                out.append(line).append('\n');
                idx++;
                continue;
            }

            String type = startMatcher.group(1);
            String name = startMatcher.group(2);
            int funcStartIdx = idx;
            int depth = braceDelta(line);
            idx++;

            Map<Integer, String> cases = new HashMap<>();
            int maxCase = -1;
            String defaultVal = null;

            while (idx < lines.length && depth > 0) {
                String bodyLine = lines[idx];
                Matcher caseMatcher = CASE_RETURN.matcher(bodyLine);
                if (caseMatcher.find()) {
                    int key = Integer.parseInt(caseMatcher.group(1));
                    cases.put(key, caseMatcher.group(2).trim());
                    if (key > maxCase) {
                        maxCase = key;
                    }
                } else if (depth == 1) {
                    Matcher defMatcher = DEFAULT_RETURN.matcher(bodyLine);
                    if (defMatcher.matches()) {
                        defaultVal = defMatcher.group(1).trim();
                    }
                }
                depth += braceDelta(bodyLine);
                idx++;
            }

            if (depth == 0 && maxCase >= 0 && defaultVal != null) {
                int size = maxCase + 1;
                String arrName = "_ez_" + name;
                out.append("const ").append(type).append(' ').append(arrName)
                        .append('[').append(size).append("] = ").append(type).append("[](");
                for (int k = 0; k < size; k++) {
                    if (k > 0) {
                        out.append(',');
                    }
                    if (k % 16 == 0) {
                        out.append('\n');
                    }
                    out.append(cases.getOrDefault(k, defaultVal));
                }
                out.append("\n);\n");
                out.append(type).append(' ').append(name).append("(int i) {\n");
                out.append("    return (i >= 0 && i < ").append(size).append(") ? ")
                        .append(arrName).append("[i] : ").append(defaultVal).append(";\n");
                out.append("}\n");
                converted++;
            } else {
                for (int j = funcStartIdx; j < idx; j++) {
                    out.append(lines[j]).append('\n');
                }
            }
        }

        if (converted > 0) {
            LOGGER.info("Optimized bcs_hud_anim.glsl: converted {} switch tables to const arrays", converted);
            return out.toString();
        }
        return null;
    }

    private static int braceDelta(String line) {
        int delta = 0;
        int len = line.length();
        for (int i = 0; i < len; i++) {
            char c = line.charAt(i);
            if (c == '/' && i + 1 < len && line.charAt(i + 1) == '/') {
                break;
            }
            if (c == '{') {
                delta++;
            } else if (c == '}') {
                delta--;
            }
        }
        return delta;
    }
}
