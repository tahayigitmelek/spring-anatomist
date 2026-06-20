package dev.anatomist.spring;

import dev.anatomist.core.model.PropertyModel;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public class ConfigurationAnalyzer {
    public List<PropertyModel> analyze(List<Path> configurationFiles) {
        List<PropertyModel> properties = new ArrayList<>();
        for (Path file : configurationFiles) {
            String fileName = file.getFileName().toString();
            if (fileName.endsWith(".properties")) {
                properties.addAll(readProperties(file));
            } else if (fileName.endsWith(".yml") || fileName.endsWith(".yaml")) {
                properties.addAll(readYaml(file));
            }
        }
        return properties;
    }

    private List<PropertyModel> readProperties(Path file) {
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        } catch (IOException exception) {
            return List.of();
        }
        return properties.stringPropertyNames().stream()
                .sorted()
                .map(key -> new PropertyModel(key, properties.getProperty(key), file, profile(file), List.of(), sensitive(key)))
                .toList();
    }

    private List<PropertyModel> readYaml(Path file) {
        try (var reader = Files.newBufferedReader(file)) {
            Object loaded = new Yaml().load(reader);
            Map<String, String> flattened = new LinkedHashMap<>();
            flatten("", loaded, flattened);
            return flattened.entrySet().stream()
                    .map(entry -> new PropertyModel(entry.getKey(), entry.getValue(), file, profile(file), List.of(), sensitive(entry.getKey())))
                    .toList();
        } catch (Exception exception) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private void flatten(String prefix, Object value, Map<String, String> flattened) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((key, nested) -> flatten(prefix.isBlank() ? key.toString() : prefix + "." + key, nested, flattened));
            return;
        }
        if (value instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                flatten(prefix + "[" + i + "]", list.get(i), flattened);
            }
            return;
        }
        if (!prefix.isBlank() && value != null) {
            flattened.put(prefix, value.toString());
        }
    }

    private static String profile(Path file) {
        String fileName = file.getFileName().toString();
        if (!fileName.startsWith("application-")) {
            return "";
        }
        return fileName.substring("application-".length()).replace(".properties", "").replace(".yml", "").replace(".yaml", "");
    }

    private static boolean sensitive(String key) {
        String normalized = key.toLowerCase(Locale.ROOT);
        return normalized.contains("password")
                || normalized.contains("secret")
                || normalized.contains("token")
                || normalized.contains("key")
                || normalized.contains("credential");
    }
}
