package xah0b.hungergames;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Настройки, которые переживают перезапуск сервера (config/hungergames.properties). */
public final class Settings {
    public static int minutes = 40;
    public static boolean customSpawn = false;
    public static int spawnX, spawnY, spawnZ;

    private Settings() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("hungergames.properties");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try (InputStream in = Files.newInputStream(f)) {
            Properties p = new Properties();
            p.load(in);
            minutes = Math.max(1, Integer.parseInt(p.getProperty("minutes", "40")));
            customSpawn = Boolean.parseBoolean(p.getProperty("customSpawn", "false"));
            spawnX = Integer.parseInt(p.getProperty("spawnX", "0"));
            spawnY = Integer.parseInt(p.getProperty("spawnY", "64"));
            spawnZ = Integer.parseInt(p.getProperty("spawnZ", "0"));
        } catch (Exception e) {
            HungerGamesMod.LOGGER.warn("Не удалось прочитать hungergames.properties", e);
        }
    }

    public static void save() {
        try (OutputStream out = Files.newOutputStream(file())) {
            Properties p = new Properties();
            p.setProperty("minutes", String.valueOf(minutes));
            p.setProperty("customSpawn", String.valueOf(customSpawn));
            p.setProperty("spawnX", String.valueOf(spawnX));
            p.setProperty("spawnY", String.valueOf(spawnY));
            p.setProperty("spawnZ", String.valueOf(spawnZ));
            p.store(out, "Hunger Games settings");
        } catch (Exception e) {
            HungerGamesMod.LOGGER.warn("Не удалось сохранить hungergames.properties", e);
        }
    }
}
