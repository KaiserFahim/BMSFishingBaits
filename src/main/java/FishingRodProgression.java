import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import me.arsmagica.PyroFishingPro;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

final class FishingRodProgression implements TabExecutor, Listener {
    private enum Rarity {
        Bronze, Silver, Gold, Diamond, Platinum, Mythical
    }

    private record Cost(Rarity rarity, int count) {
        String description() {
            return count + " " + rarity + " fish";
        }
    }

    private record Rod(String id, String name, int level, int catches, int speed, int luck, Cost... costs) {
        NamespacedKey model() {
            return new NamespacedKey("bms_fishing_gear", id + "_fishing_rod");
        }

        String bonuses() {
            return speed + "% shorter bite wait" + (luck == 0 ? "" : ", +" + luck + "% base Silver and Gold odds");
        }
    }

    private static final List<Rod> RODS = List.of(
        new Rod("copper", "Copper", 8, 100, 2, 0, new Cost(Rarity.Bronze, 24)),
        new Rod("iron", "Iron", 12, 180, 3, 1, new Cost(Rarity.Bronze, 28)),
        new Rod("golden", "Golden", 16, 275, 4, 2, new Cost(Rarity.Bronze, 32)),
        new Rod("diamond", "Diamond", 20, 400, 5, 4, new Cost(Rarity.Silver, 14)),
        new Rod("netherite", "Netherite", 25, 550, 7, 6, new Cost(Rarity.Silver, 20)),
        new Rod("end", "End", 30, 750, 9, 7, new Cost(Rarity.Silver, 28)),
        new Rod("sculk", "Sculk", 35, 1000, 11, 9, new Cost(Rarity.Gold, 12)),
        new Rod("ice", "Ice", 40, 1300, 13, 11, new Cost(Rarity.Gold, 16)),
        new Rod("nether", "Nether", 45, 1650, 15, 13, new Cost(Rarity.Gold, 23)),
        new Rod("amethyst", "Amethyst", 50, 2050, 17, 15, new Cost(Rarity.Gold, 30)),
        new Rod("magma", "Magma", 55, 2550, 19, 17, new Cost(Rarity.Diamond, 7)),
        new Rod("gemstone", "Gemstone", 60, 3150, 21, 19, new Cost(Rarity.Diamond, 10)),
        new Rod("slime", "Slime", 65, 3850, 23, 21, new Cost(Rarity.Diamond, 14)),
        new Rod("molten", "Molten", 70, 4650, 25, 23, new Cost(Rarity.Diamond, 19)),
        new Rod("prismarine", "Prismarine", 80, 5650, 28, 24, new Cost(Rarity.Diamond, 24), new Cost(Rarity.Platinum, 5)),
        new Rod("coral", "Coral", 90, 7000, 32, 25, new Cost(Rarity.Diamond, 30), new Cost(Rarity.Platinum, 8), new Cost(Rarity.Mythical, 2))
    );
    private static final List<Integer> ROD_SLOTS = List.of(
            10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 30, 32);

    private static final class RodMenu implements InventoryHolder {
        private final Inventory inventory = Bukkit.createInventory(this, 45,
                Component.text("BMS Fishing Rods", NamedTextColor.AQUA));

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final PyroFishingPro pyro;
    private final NamespacedKey ownerKey;
    private final NamespacedKey tierKey;
    private final NamespacedKey castTierKey;
    private final NamespacedKey fishTierKey;
    private final NamespacedKey fishNumberKey;

    FishingRodProgression(JavaPlugin plugin, PyroFishingPro pyro) {
        this.pyro = pyro;
        ownerKey = new NamespacedKey(plugin, "rod_owner");
        tierKey = new NamespacedKey(plugin, "rod_tier");
        castTierKey = new NamespacedKey(plugin, "cast_rod_tier");
        fishTierKey = new NamespacedKey(pyro, "tier");
        fishNumberKey = new NamespacedKey(pyro, "fishnumber");
    }

    private int tier(ItemStack item, Player player) {
        if (item.getType() != Material.FISHING_ROD) return -1;
        var meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        String owner = data.get(ownerKey, PersistentDataType.STRING);
        if (owner == null) {
            return !meta.hasItemModel() || NamespacedKey.minecraft("fishing_rod").equals(meta.getItemModel()) ? 0 : -1;
        }
        if (!owner.equals(player.getUniqueId().toString())) return -1;
        int tier = data.getOrDefault(tierKey, PersistentDataType.INTEGER, -1);
        if (tier <= 0 || tier > RODS.size()) return -1;
        // Existing rods retain their model when the upgrade order changes.
        for (int index = 0; index < RODS.size(); index++) {
            if (RODS.get(index).model().equals(meta.getItemModel())) return index + 1;
        }
        return -1;
    }

    double speed(PlayerFishEvent event, ItemStack item) {
        int tier = tier(item, event.getPlayer());
        if (tier <= 0) return 1.0;
        updateBonusLore(item, RODS.get(tier - 1));
        event.getHook().getPersistentDataContainer().set(castTierKey, PersistentDataType.INTEGER, tier);
        return (100 - RODS.get(tier - 1).speed()) / 100.0;
    }

    double luck(PlayerFishEvent event, ItemStack item) {
        int tier = tier(item, event.getPlayer());
        if (tier <= 0 || tier != event.getHook().getPersistentDataContainer()
                .getOrDefault(castTierKey, PersistentDataType.INTEGER, 0)) return 1.0;
        return (100 + RODS.get(tier - 1).luck()) / 100.0;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Run this command in game to open the fishing rod menu.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("upgrade")) {
            tryUpgrade(player);
        } else if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("list"))) {
            ItemStack held = player.getInventory().getItemInMainHand();
            int tier = tier(held, player);
            if (tier > 0) updateBonusLore(held, RODS.get(tier - 1));
            RodMenu menu = new RodMenu();
            renderMenu(player, menu.getInventory());
            player.openInventory(menu.getInventory());
        } else {
            player.sendMessage(text("Use /fishingrods, /fishingrods list, or /fishingrods upgrade.", NamedTextColor.YELLOW));
        }
        return true;
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void openFishRodAlias(PlayerCommandPreprocessEvent event) {
        if (!event.getMessage().equalsIgnoreCase("/fish rod")) return;
        event.setCancelled(true);
        event.getPlayer().performCommand("bmsfishingbaits:fishingrods");
    }

    private void renderMenu(Player player, Inventory menu) {
        var progress = pyro.b().a(player);
        int level = progress.c();
        // Pyro 4.9.33 sums its six custom fish rarity counters here.
        int catches = progress.b().a();
        int held = tier(player.getInventory().getItemInMainHand(), player);
        ItemStack[] storage = player.getInventory().getStorageContents();
        ItemStack guide = new ItemStack(Material.BOOK);
        var guideMeta = guide.getItemMeta();
        guideMeta.displayName(text("Fishing level " + level, NamedTextColor.AQUA));
        guideMeta.lore(List.of(
                text("Hold your previous rod and left-click the next upgrade.", NamedTextColor.GRAY),
                text("Lifetime custom catches count toward every milestone.", NamedTextColor.GRAY),
                text("Upgrade fish are taken from your inventory.", NamedTextColor.GRAY),
                text("If several prices are listed, only one is charged.", NamedTextColor.GRAY)));
        guide.setItemMeta(guideMeta);
        menu.setItem(4, guide);

        for (int index = 0; index < RODS.size(); index++) {
            Rod rod = RODS.get(index);
            ItemStack icon = new ItemStack(Material.FISHING_ROD);
            var meta = icon.getItemMeta();
            meta.setItemModel(rod.model());
            meta.setHideTooltip(false);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
            meta.displayName(text(rod.name() + " Fishing Rod", NamedTextColor.AQUA));
            List<Component> lore = new ArrayList<>();
            lore.add(text(rod.speed() + "% shorter bite wait", NamedTextColor.GREEN));
            if (rod.luck() > 0) {
                lore.add(text("+" + rod.luck() + "% base Silver and Gold odds", NamedTextColor.GREEN));
            }
            lore.add(Component.empty());
            lore.add(requirement("Fishing level " + level + " / " + rod.level(), level >= rod.level()));
            lore.add(requirement("Lifetime custom catches " + catches + " / " + rod.catches(),
                    catches >= rod.catches()));
            lore.add(requirement("Hold " + previousRod(index), held == index));
            if (rod.costs().length > 1) {
                lore.add(text("Any one of these fish costs", NamedTextColor.GRAY));
            }
            for (Cost cost : rod.costs()) {
                int count = countFish(storage, cost);
                lore.add(requirement(cost.rarity() + " fish " + count + " / " + cost.count(), count >= cost.count()));
            }
            lore.add(Component.empty());
            if (held == index + 1) {
                lore.add(text("Currently held", NamedTextColor.AQUA));
                meta.setEnchantmentGlintOverride(true);
            } else if (held == index && level >= rod.level() && catches >= rod.catches()
                    && affordable(rod, storage) != null) {
                lore.add(text("Left-click to upgrade", NamedTextColor.GREEN));
            } else {
                lore.add(text("Upgrade locked", NamedTextColor.GRAY));
            }
            meta.lore(lore);
            icon.setItemMeta(meta);
            menu.setItem(ROD_SLOTS.get(index), icon);
        }
    }

    @EventHandler
    public void clickMenu(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof RodMenu) || !(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        if (event.getClick() != ClickType.LEFT) return;
        int selected = ROD_SLOTS.indexOf(event.getRawSlot());
        if (selected < 0) return;
        int held = tier(player.getInventory().getItemInMainHand(), player);
        if (held == selected) {
            tryUpgrade(player);
        } else if (held != selected + 1) {
            player.sendMessage(text("Hold " + previousRod(selected) + " to unlock this upgrade.", NamedTextColor.YELLOW));
        }
        renderMenu(player, top);
    }

    @EventHandler
    public void dragMenu(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof RodMenu) {
            event.setCancelled(true);
        }
    }

    private static String previousRod(int index) {
        return index == 0 ? "a vanilla fishing rod" : "your " + RODS.get(index - 1).name() + " Fishing Rod";
    }

    private void tryUpgrade(Player player) {
        var inventory = player.getInventory();
        ItemStack held = inventory.getItemInMainHand();
        int tier = tier(held, player);
        if (tier < 0 || held.getAmount() != 1) {
            player.sendMessage(text("Hold one vanilla fishing rod or your own BMS progression rod.", NamedTextColor.YELLOW));
            return;
        }
        if (tier == RODS.size()) {
            player.sendMessage(text("Your Coral Fishing Rod is the final upgrade.", NamedTextColor.AQUA));
            return;
        }
        Rod next = RODS.get(tier);
        var progress = pyro.b().a(player);
        int level = progress.c();
        if (level < next.level()) {
            player.sendMessage(text("Reach fishing level " + next.level() + " to unlock the "
                    + next.name() + " Fishing Rod. Your level is " + level + ".", NamedTextColor.YELLOW));
            return;
        }
        int catches = progress.b().a();
        if (catches < next.catches()) {
            player.sendMessage(text("Catch " + next.catches() + " custom fish to unlock the "
                    + next.name() + " Fishing Rod. Your total is " + catches + ".", NamedTextColor.YELLOW));
            return;
        }
        ItemStack[] storage = inventory.getStorageContents();
        Cost cost = affordable(next, storage);
        if (cost == null) {
            List<String> prices = java.util.Arrays.stream(next.costs()).map(Cost::description).toList();
            player.sendMessage(text("This upgrade requires " + String.join(" or ", prices)
                    + " in your inventory.", NamedTextColor.YELLOW));
            return;
        }
        int remaining = cost.count();
        for (int slot = 0; slot < storage.length && remaining > 0; slot++) {
            ItemStack fish = storage[slot];
            if (!matches(fish, cost)) continue;
            int removed = Math.min(remaining, fish.getAmount());
            int leftover = fish.getAmount() - removed;
            storage[slot] = leftover == 0 ? null : fish.asQuantity(leftover);
            remaining -= removed;
        }
        storage[inventory.getHeldItemSlot()] = upgrade(held, player.getUniqueId(), tier, next);
        inventory.setStorageContents(storage);
        player.sendMessage(text("Upgraded to " + next.name() + " Fishing Rod for " + cost.description()
                + ". " + next.bonuses() + ".", NamedTextColor.GREEN));
    }

    private Cost affordable(Rod rod, ItemStack[] storage) {
        for (Cost cost : rod.costs()) {
            if (countFish(storage, cost) >= cost.count()) return cost;
        }
        return null;
    }

    private int countFish(ItemStack[] storage, Cost cost) {
        int count = 0;
        for (ItemStack fish : storage) {
            if (matches(fish, cost)) count += fish.getAmount();
        }
        return count;
    }

    private boolean matches(ItemStack fish, Cost cost) {
        if (fish == null || fish.getType() == Material.FISHING_ROD || !fish.hasItemMeta()) return false;
        var data = fish.getItemMeta().getPersistentDataContainer();
        return data.has(fishNumberKey, PersistentDataType.INTEGER)
                && cost.rarity().name().equalsIgnoreCase(data.get(fishTierKey, PersistentDataType.STRING));
    }

    private static Component requirement(String value, boolean met) {
        return text(value, met ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
    }

    private static Component text(String value, NamedTextColor color) {
        return Component.text(value, color).decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack upgrade(ItemStack held, UUID owner, int tier, Rod next) {
        var result = held.clone();
        var meta = result.getItemMeta();
        var data = meta.getPersistentDataContainer();
        data.set(ownerKey, PersistentDataType.STRING, owner.toString());
        data.set(tierKey, PersistentDataType.INTEGER, tier + 1);
        meta.setItemModel(next.model());
        meta.displayName(Component.text(next.name() + " Fishing Rod", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));
        result.setItemMeta(meta);
        updateBonusLore(result, next);
        return result;
    }

    private static void updateBonusLore(ItemStack item, Rod rod) {
        var meta = item.getItemMeta();
        List<Component> previous = meta.lore();
        Component bonus = bonusLine(rod);
        if (previous != null && !previous.isEmpty() && previous.getFirst().equals(bonus)) return;
        var lore = previous == null ? new ArrayList<Component>() : new ArrayList<>(previous);
        lore.removeIf(line -> line instanceof net.kyori.adventure.text.TextComponent value
                && value.content().startsWith("Rod bonus · "));
        lore.addFirst(bonus);
        meta.lore(lore);
        item.setItemMeta(meta);
    }

    private static Component bonusLine(Rod rod) {
        return Component.text("Rod bonus · " + rod.bonuses(), NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? List.of("list", "upgrade").stream().filter(s -> s.startsWith(args[0])).toList() : List.of();
    }
}
