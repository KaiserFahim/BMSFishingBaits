import java.util.IdentityHashMap;
import java.util.Map;
import me.arsmagica.PyroFishingPro;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

public final class BMSFishingBaits extends JavaPlugin implements Listener {
    private static final String SILVER = "Settings.General.ChanceToCatch.Silver";
    private static final String GOLD = "Settings.General.ChanceToCatch.Gold";
    private static final String PYRO_LISTENER = "me.arsmagica.a";
    private static final Map<String, Double> LUCK = Map.of(
        "bms_worm_bait", 1.05, "bms_jellyfish_tentacle_bait", 1.08,
        "bms_common_fishing_bait", 1.15, "bms_rare_fishing_bait", 1.20,
        "bms_epic_fishing_bait", 1.25, "bms_legendary_fishing_bait", 1.30);
    private static final Map<String, Double> SPEED = Map.of(
        "bms_corn_bait", 0.85, "bms_dough_balls_bait", 0.90);

    private final Map<RegisteredListener, RegisteredListener> wrapped = new IdentityHashMap<>();
    private JavaPlugin pyro;
    private NamespacedKey baitKey;
    private NamespacedKey usesKey;

    @Override
    public void onEnable() {
        pyro = (JavaPlugin) Bukkit.getPluginManager().getPlugin("PyroFishingPro");
        if (pyro == null || !pyro.isEnabled() || !pyro.getPluginMeta().getVersion().equals("4.9.33")) {
            getLogger().severe("The bait integration requires PyroFishingPro 4.9.33.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        baitKey = new NamespacedKey(pyro, "bait");
        usesKey = new NamespacedKey(pyro, "uses");
        if (!wrapPyroHandlers()) {
            getLogger().severe("Pyro fishing listener unavailable. Bait effects are disabled.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        var progression = new FishingRodProgression(this, (PyroFishingPro) pyro);
        var rods = java.util.Objects.requireNonNull(getCommand("fishingrods"));
        rods.setExecutor(progression);
        rods.setTabCompleter(progression);
        rodProgression = progression;
        Bukkit.getPluginManager().registerEvents(progression, this);
        getLogger().info("Enabled eight bait modifiers and the 16-rod upgrade menu for PyroFishingPro.");
    }

    private FishingRodProgression rodProgression;

    private boolean wrapPyroHandlers() {
        var handlers = PlayerFishEvent.getHandlerList();
        for (RegisteredListener original : handlers.getRegisteredListeners()) {
            if (original.getPlugin() != pyro || !original.getListener().getClass().getName().equals(PYRO_LISTENER)) {
                continue;
            }
            var replacement = new RegisteredListener(original.getListener(), (listener, event) -> {},
                    original.getPriority(), pyro, original.isIgnoringCancelled()) {
                @Override
                public void callEvent(Event event) throws EventException {
                    PlayerFishEvent fish = (PlayerFishEvent) event;
                    if (fish.isCancelled() || fish.getState() != PlayerFishEvent.State.CAUGHT_FISH
                            || !Bukkit.isPrimaryThread()) {
                        original.callEvent(event);
                        return;
                    }
                    double multiplier = LUCK.getOrDefault(bait(fish), 1.0)
                            * rodProgression.luck(fish, fishingRod(fish));
                    if (multiplier == 1.0) {
                        original.callEvent(event);
                        return;
                    }
                    FileConfiguration config = pyro.getConfig();
                    Object originalSilver = config.get(SILVER);
                    Object originalGold = config.get(GOLD);
                    try {
                        config.set(SILVER, config.getDouble(SILVER) * multiplier);
                        config.set(GOLD, config.getDouble(GOLD) * multiplier);
                        original.callEvent(event);
                    } finally {
                        config.set(SILVER, originalSilver);
                        config.set(GOLD, originalGold);
                    }
                }
            };
            handlers.unregister(original);
            handlers.register(replacement);
            wrapped.put(replacement, original);
        }
        return !wrapped.isEmpty();
    }

    private ItemStack fishingRod(PlayerFishEvent event) {
        EquipmentSlot hand = event.getHand();
        if (hand == null) {
            hand = event.getPlayer().getInventory().getItemInMainHand().getType() == Material.FISHING_ROD
                    ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        }
        return event.getPlayer().getInventory().getItem(hand);
    }

    private String bait(PlayerFishEvent event) {
        ItemStack rod = fishingRod(event);
        if (rod.getType() != Material.FISHING_ROD || !rod.hasItemMeta()) return "";
        var tags = rod.getItemMeta().getPersistentDataContainer();
        if (tags.getOrDefault(usesKey, PersistentDataType.INTEGER, 0) <= 0) return "";
        return tags.getOrDefault(baitKey, PersistentDataType.STRING, "");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void shortenWait(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.FISHING) return;
        double multiplier = SPEED.getOrDefault(bait(event), 1.0)
                * rodProgression.speed(event, fishingRod(event));
        if (multiplier == 1.0) return;
        var hook = event.getHook();
        int min = Math.max(1, (int) Math.round(hook.getMinWaitTime() * multiplier));
        int max = Math.max(min, (int) Math.round(hook.getMaxWaitTime() * multiplier));
        hook.setWaitTime(min, max);
        int remaining = hook.getWaitTime();
        if (remaining > 0) hook.setWaitTime(Math.max(1, (int) Math.round(remaining * multiplier)));
    }

    @Override
    public void onDisable() {
        var handlers = PlayerFishEvent.getHandlerList();
        wrapped.forEach((replacement, original) -> {
            handlers.unregister(replacement);
            if (pyro.isEnabled()) handlers.register(original);
        });
        wrapped.clear();
    }
}
