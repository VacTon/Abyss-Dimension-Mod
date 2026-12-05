package io.github.vacton.abyss.controller;

import io.github.vacton.abyss.database.DatabaseConnection;
import io.github.vacton.abyss.database.StatsRepository;
import io.github.vacton.abyss.model.PlayerProfile;
import io.github.vacton.abyss.model.PowerRecord;
import io.github.vacton.abyss.network.BookState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Controller: the link between the game and Huy's database.
 *
 * It owns the DatabaseConnection and StatsRepository, and only ever touches them on the single
 * database thread (AsyncRunner). Every method that reads or writes the database returns a
 * CompletableFuture, so callers on the server thread never block. To continue on the server thread
 * when the result is ready, use:
 *
 *     service.deposit(uuid, 5).whenCompleteAsync((balance, error) -> { ... }, service.serverExecutor());
 *
 * This class has no screens, menus or items in it. Whatever UI is built later (slot menu, buttons,
 * commands) only needs to call these methods.
 */
public final class EssenceService {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    /** Set while a world is running, null otherwise (or if the database failed to open). */
    private static volatile EssenceService instance;

    private final MinecraftServer server;
    private final AsyncRunner runner;

    // These two are only used on the database thread.
    private DatabaseConnection connection;
    private StatsRepository repository;

    /** All powers (name, cost, cooldown in seconds), read once at start. Read-only afterwards. */
    private volatile List<PowerRecord> powers = List.of();

    private EssenceService(MinecraftServer server, AsyncRunner runner) {
        this.server = server;
        this.runner = runner;
    }

    /** The running service, or null if there is none (no world loaded, or the database failed to open). */
    public static EssenceService get() {
        return instance;
    }

    /**
     * Open the database for this world: [world folder]/abyss/abyss.db. Called when the server has started.
     * If it fails, the error is logged and get() stays null, so the rest of the mod keeps working.
     */
    public static void start(MinecraftServer server) {
        Path dbFile = server.getWorldPath(LevelResource.ROOT).resolve("abyss").resolve("abyss.db").normalize();
        AsyncRunner runner = new AsyncRunner("abyss-database");
        EssenceService service = new EssenceService(server, runner);

        try {
            // The connection is created ON the database thread, so only that thread ever uses it.
            runner.submit(() -> {
                service.connection = new DatabaseConnection(dbFile);
                service.connection.initSchema();
                service.repository = new StatsRepository(service.connection);
                service.powers = List.copyOf(service.repository.getAllPowers());
            }).join();
            instance = service;
            LOGGER.info("Abyss database ready at {}", dbFile);
        } catch (RuntimeException e) {
            LOGGER.error("Could not open the Abyss database at {}. Essence features are disabled.", dbFile, e);
            runner.close();
        }
    }

    /** Finish pending database work and close the database. Called when the server has stopped. */
    public static void stop() {
        EssenceService service = instance;
        instance = null;
        if (service == null) {
            return;
        }

        try {
            service.runner.submit(() -> service.connection.close()).join();
        } catch (RuntimeException e) {
            LOGGER.error("Failed to close the Abyss database", e);
        }
        service.runner.close();
    }

    /** Runs tasks on the server thread. Pass it to whenCompleteAsync to come back from the database thread. */
    public Executor serverExecutor() {
        return server;
    }

    /** Create the player's profile if it is their first time. Called on join. */
    public void onPlayerJoin(ServerPlayer player) {
        UUID uuid = player.getUUID();
        String name = player.getName().getString();
        long now = nowSeconds();

        runner.submit(() -> repository.loadOrCreateProfile(uuid, name, now))
                .exceptionally(error -> {
                    LOGGER.error("Could not load profile of {}", name, error);
                    return null;
                });
    }

    /** Save the "last seen" time. Called on disconnect. */
    public void onPlayerLeave(ServerPlayer player) {
        UUID uuid = player.getUUID();
        String name = player.getName().getString();
        long now = nowSeconds();

        runner.submit(() -> repository.touchLastSeen(uuid, now))
                .exceptionally(error -> {
                    LOGGER.error("Could not save last seen of {}", name, error);
                    return null;
                });
    }

    /** Everything the book screen needs: the player's essence and all powers. */
    public CompletableFuture<BookState> loadBookState(UUID uuid, String username) {
        long now = nowSeconds();

        return runner.submit(() -> {
            // loadOrCreateProfile is safe to call any time: it only inserts if the player is missing.
            PlayerProfile profile = repository.loadOrCreateProfile(uuid, username, now);

            List<BookState.PowerEntry> entries = new ArrayList<>();
            for (PowerRecord power : repository.getAllPowers()) {
                // Cooldown is stored in seconds. remaining = 0 until cooldowns are implemented (step c).
                entries.add(new BookState.PowerEntry(
                        power.powerId(), power.powerName(), power.cost(), (int) Math.ceil(power.cooldown()), 0));
            }
            return new BookState(profile.darknessEssence(), entries);
        });
    }

    /** All powers from the database. Loaded once when the world started, so this never touches the disk. */
    public List<PowerRecord> powers() {
        return powers;
    }

    public Optional<PowerRecord> findPower(int powerId) {
        return powers.stream().filter(power -> power.powerId() == powerId).findFirst();
    }

    public Optional<PowerRecord> findPowerByName(String name) {
        return powers.stream().filter(power -> power.powerName().equalsIgnoreCase(name)).findFirst();
    }

    /**
     * Add essence to the player's balance. The CALLER must already have taken the items from the player,
     * and must give them back if the returned future fails.
     *
     * @param amount how many essence to add, must be greater than 0
     * @return the new balance
     */
    public CompletableFuture<Integer> deposit(UUID uuid, int amount) {
        if (amount <= 0) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("deposit amount must be > 0: " + amount));
        }
        return runner.submit(() -> repository.addEssence(uuid, amount));
    }

    /**
     * Take essence from the player's balance, only if they have enough.
     *
     * @param amount how many essence to take, must be greater than 0
     * @return true if it was paid. False if the player has less than amount, in which case nothing changed.
     */
    public CompletableFuture<Boolean> spend(UUID uuid, int amount) {
        if (amount <= 0) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("spend amount must be > 0: " + amount));
        }
        return runner.submit(() -> repository.spendEssence(uuid, amount));
    }

    // TODO: confirm with Huy whether first_login / last_seen are seconds or milliseconds. Seconds for now.
    private static long nowSeconds() {
        return Instant.now().getEpochSecond();
    }
}
