package io.github.lijinhong11.entityengine;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.github.lijinhong11.entityengine.core.bootstrap.CoreRuntime;
import io.github.lijinhong11.entityengine.core.command.CoreCommandRegistrar;
import io.github.lijinhong11.entityengine.core.config.ConfigDiagnostic;
import io.github.lijinhong11.entityengine.core.config.ConfigLoadResult;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.config.load.ConfigLoader;
import io.github.lijinhong11.entityengine.core.integration.mythic.MythicIntegration;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public final class EntityEnginePlugin extends JavaPlugin {
    private static final List<String> CONFIG_DIRECTORIES =
            List.of("Mobs", "Skills", "DropTables", "Spawners", "Scenes", "Encounters", "TriggerZones");

    private ConfigLoader configLoader;
    private CoreRuntime runtime;
    private CoreCommandRegistrar commands;
    private Object mythicComponents;

    @Override
    public void onLoad() {
        getLogger().info("Loading EntityEngine core runtime.");
        mythicComponents = MythicIntegration.registerComponentsEarly(this);
    }

    @Override
    public void onEnable() {
        try {
            prepareDataFolders();
        } catch (IOException exception) {
            getLogger().log(Level.SEVERE, "Could not prepare configuration directories", exception);
            disable();
            return;
        }

        ExternalContentProvider external = MythicIntegration.discover(this, mythicComponents);
        DefinitionRegistry definitions = new DefinitionRegistry();
        configLoader = new ConfigLoader(this, getDataFolder().toPath(), external);
        ConfigLoadResult candidate = configLoader.load();
        logDiagnostics(candidate);
        if (!candidate.successful()) {
            getLogger().severe("EntityEngine configuration is invalid; runtime startup was aborted.");
            disable();
            return;
        }
        definitions.install(candidate.snapshot());

        try {
            runtime = new CoreRuntime(this, definitions, external);
            Bukkit.getServicesManager().register(EntityEngineApi.class, runtime.api(), this, ServicePriority.Normal);
            commands = new CoreCommandRegistrar(this, runtime.api(), this::reloadCore, configLoader::load);
            commands.register();
        } catch (RuntimeException | LinkageError exception) {
            getLogger().log(Level.SEVERE, "Could not start EntityEngine core runtime", exception);
            disable();
        }
    }

    @Override
    public void onDisable() {
        if (commands != null) {
            commands.unregister();
            commands = null;
        }
        Bukkit.getServicesManager().unregisterAll(this);
        if (runtime != null) {
            runtime.shutdown();
            runtime = null;
        }
        Bukkit.getScheduler().cancelTasks(this);
        configLoader = null;
        MythicIntegration.unregisterComponents(this, mythicComponents);
        mythicComponents = null;
    }

    private ConfigLoadResult reloadCore() {
        ConfigLoadResult candidate = configLoader.load();
        logDiagnostics(candidate);
        if (candidate.successful()) runtime.reload(candidate.snapshot());
        return candidate;
    }

    private void prepareDataFolders() throws IOException {
        Path dataFolder = getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        for (String directory : CONFIG_DIRECTORIES) {
            Path target = dataFolder.resolve(directory);
            if (Files.notExists(target)) {
                Files.createDirectories(target);
                copyBundledDirectory(directory, target);
            }
        }
    }

    private void copyBundledDirectory(String directory, Path target) throws IOException {
        URI location;
        try {
            location = EntityEnginePlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        } catch (Exception exception) {
            throw new IOException("Cannot locate bundled resources", exception);
        }
        Path path = Path.of(location);
        if ("file".equals(location.getScheme()) && Files.isDirectory(path)) {
            copyDirectory(path.resolve(directory), target);
            return;
        }
        URI jar = URI.create("jar:" + location);
        try (FileSystem fileSystem = FileSystems.newFileSystem(jar, Map.of())) {
            copyDirectory(fileSystem.getPath("/" + directory), target);
        }
    }

    private static void copyDirectory(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source)) return;
        try (var paths = Files.walk(source)) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                Path destination = target.resolve(source.relativize(path).toString());
                Files.createDirectories(destination.getParent());
                try (InputStream input = Files.newInputStream(path)) {
                    Files.copy(input, destination);
                }
            }
        }
    }

    private void logDiagnostics(ConfigLoadResult result) {
        for (ConfigDiagnostic diagnostic : result.diagnostics()) {
            Level level = diagnostic.severity() == ConfigDiagnostic.Severity.ERROR ? Level.SEVERE : Level.WARNING;
            getLogger().log(level, diagnostic.file() + (diagnostic.path().isBlank() ? "" : " [" + diagnostic.path() + "]")
                    + ": " + diagnostic.message());
        }
    }

    private void disable() {
        Bukkit.getPluginManager().disablePlugin(this);
    }
}
