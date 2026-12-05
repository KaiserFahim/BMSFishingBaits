/*
 * Decompiled with CFR 0.152.
 */
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import me.arsmagica.PyroFishingPro;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.FishHook;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

public final class BMSFishingBaits
extends JavaPlugin
implements Listener {
    private static final String SILVER = "Settings.General.ChanceToCatch.Silver";
    private static final String GOLD = "Settings.General.ChanceToCatch.Gold";
    private static final String PYRO_LISTENER = "me.arsmagica.a";
    private static final Map<String, Double> LUCK = Map.of("bms_worm_bait", 1.05, "bms_jellyfish_tentacle_bait", 1.08, "bms_common_fishing_bait", 1.15, "bms_rare_fishing_bait", 1.2, "bms_epic_fishing_bait", 1.25, "bms_legendary_fishing_bait", 1.3);
    private static final Map<String, Double> SPEED = Map.of("bms_corn_bait", 0.85, "bms_dough_balls_bait", 0.9);
    private final Map<RegisteredListener, RegisteredListener> wrapped = new IdentityHashMap<RegisteredListener, RegisteredListener>();
    private JavaPlugin pyro;
    private NamespacedKey baitKey;
    private NamespacedKey usesKey;
    private FishingRodProgression rodProgression;

    public void onEnable() {
        this.pyro = (JavaPlugin)Bukkit.getPluginManager().getPlugin("PyroFishingPro");
        if (this.pyro == null || !this.pyro.isEnabled() || !this.pyro.getPluginMeta().getVersion().equals("4.9.33")) {
            this.getLogger().severe("The bait integration requires PyroFishingPro 4.9.33.");
            Bukkit.getPluginManager().disablePlugin((Plugin)this);
            return;
        }
        this.baitKey = new NamespacedKey((Plugin)this.pyro, "bait");
        this.usesKey = new NamespacedKey((Plugin)this.pyro, "uses");
        if (!this.wrapPyroHandlers()) {
            this.getLogger().severe("Pyro fishing listener unavailable. Bait effects are disabled.");
            Bukkit.getPluginManager().disablePlugin((Plugin)this);
            return;
        }
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)this);
        FishingRodProgression fishingRodProgression = new FishingRodProgression(this, (PyroFishingPro)this.pyro);
        PluginCommand pluginCommand = Objects.requireNonNull(this.getCommand("fishingrods"));
        pluginCommand.setExecutor((CommandExecutor)fishingRodProgression);
        pluginCommand.setTabCompleter((TabCompleter)fishingRodProgression);
        this.rodProgression = fishingRodProgression;
        Bukkit.getPluginManager().registerEvents((Listener)fishingRodProgression, (Plugin)this);
        this.getLogger().info("Enabled eight bait modifiers and the 16-rod upgrade menu for PyroFishingPro.");
    }

    private boolean wrapPyroHandlers() {
        HandlerList handlerList = PlayerFishEvent.getHandlerList();
        for (final RegisteredListener registeredListener : handlerList.getRegisteredListeners()) {
            if (registeredListener.getPlugin() != this.pyro || !registeredListener.getListener().getClass().getName().equals(PYRO_LISTENER)) continue;
            RegisteredListener registeredListener2 = new RegisteredListener(this, registeredListener.getListener(), (listener, event) -> {}, registeredListener.getPriority(), (Plugin)this.pyro, registeredListener.isIgnoringCancelled()){
                final /* synthetic */ BMSFishingBaits this$0;
                {
                    BMSFishingBaits bMSFishingBaits2 = bMSFishingBaits;
                    Objects.requireNonNull(bMSFishingBaits2);
                    this.this$0 = bMSFishingBaits2;
                    super(listener, eventExecutor, eventPriority, plugin, bl);
                }

                /*
                 * WARNING - Removed try catching itself - possible behaviour change.
                 */
                public void callEvent(Event event) throws EventException {
                    PlayerFishEvent playerFishEvent = (PlayerFishEvent)event;
                    if (playerFishEvent.isCancelled() || playerFishEvent.getState() != PlayerFishEvent.State.CAUGHT_FISH || !Bukkit.isPrimaryThread()) {
                        registeredListener.callEvent(event);
                        return;
                    }
                    double d = LUCK.getOrDefault(this.this$0.bait(playerFishEvent), 1.0) * this.this$0.rodProgression.luck(playerFishEvent, this.this$0.fishingRod(playerFishEvent));
                    if (d == 1.0) {
                        registeredListener.callEvent(event);
                        return;
                    }
                    FileConfiguration fileConfiguration = this.this$0.pyro.getConfig();
                    Object object = fileConfiguration.get(BMSFishingBaits.SILVER);
                    Object object2 = fileConfiguration.get(BMSFishingBaits.GOLD);
                    try {
                        fileConfiguration.set(BMSFishingBaits.SILVER, (Object)(fileConfiguration.getDouble(BMSFishingBaits.SILVER) * d));
                        fileConfiguration.set(BMSFishingBaits.GOLD, (Object)(fileConfiguration.getDouble(BMSFishingBaits.GOLD) * d));
                        registeredListener.callEvent(event);
                    }
                    finally {
                        fileConfiguration.set(BMSFishingBaits.SILVER, object);
                        fileConfiguration.set(BMSFishingBaits.GOLD, object2);
                    }
                }
            };
            handlerList.unregister(registeredListener);
            handlerList.register(registeredListener2);
            this.wrapped.put(registeredListener2, registeredListener);
        }
        return !this.wrapped.isEmpty();
    }

    private ItemStack fishingRod(PlayerFishEvent playerFishEvent) {
        EquipmentSlot equipmentSlot = playerFishEvent.getHand();
        if (equipmentSlot == null) {
            equipmentSlot = playerFishEvent.getPlayer().getInventory().getItemInMainHand().getType() == Material.FISHING_ROD ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        }
        return playerFishEvent.getPlayer().getInventory().getItem(equipmentSlot);
    }

    private String bait(PlayerFishEvent playerFishEvent) {
        ItemStack itemStack = this.fishingRod(playerFishEvent);
        if (itemStack.getType() != Material.FISHING_ROD || !itemStack.hasItemMeta()) {
            return "";
        }
        PersistentDataContainer persistentDataContainer = itemStack.getItemMeta().getPersistentDataContainer();
        if ((Integer)persistentDataContainer.getOrDefault(this.usesKey, PersistentDataType.INTEGER, (Object)0) <= 0) {
            return "";
        }
        return (String)persistentDataContainer.getOrDefault(this.baitKey, PersistentDataType.STRING, (Object)"");
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void shortenWait(PlayerFishEvent playerFishEvent) {
        if (playerFishEvent.getState() != PlayerFishEvent.State.FISHING) {
            return;
        }
        double d = SPEED.getOrDefault(this.bait(playerFishEvent), 1.0) * this.rodProgression.speed(playerFishEvent, this.fishingRod(playerFishEvent));
        if (d == 1.0) {
            return;
        }
        FishHook fishHook = playerFishEvent.getHook();
        int n = Math.max(1, (int)Math.round((double)fishHook.getMinWaitTime() * d));
        int n2 = Math.max(n, (int)Math.round((double)fishHook.getMaxWaitTime() * d));
        fishHook.setWaitTime(n, n2);
        int n3 = fishHook.getWaitTime();
        if (n3 > 0) {
            fishHook.setWaitTime(Math.max(1, (int)Math.round((double)n3 * d)));
        }
    }

    public void onDisable() {
        HandlerList handlerList = PlayerFishEvent.getHandlerList();
        this.wrapped.forEach((registeredListener, registeredListener2) -> {
            handlerList.unregister(registeredListener);
            if (this.pyro.isEnabled()) {
                handlerList.register(registeredListener2);
            }
        });
        this.wrapped.clear();
    }
}

