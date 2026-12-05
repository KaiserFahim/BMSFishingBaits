/*
 * Decompiled with CFR 0.152.
 */
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import me.arsmagica.PyroFishingPro;
import me.arsmagica.i.c;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class FishingRodProgression
implements TabExecutor,
Listener {
    private static final List<Rod> RODS = List.of(new Rod("copper", "Copper", 8, 100, 2, 0, new Cost(Rarity.Bronze, 24)), new Rod("iron", "Iron", 12, 180, 3, 1, new Cost(Rarity.Bronze, 28)), new Rod("golden", "Golden", 16, 275, 4, 2, new Cost(Rarity.Bronze, 32)), new Rod("diamond", "Diamond", 20, 400, 5, 4, new Cost(Rarity.Silver, 14)), new Rod("netherite", "Netherite", 25, 550, 7, 6, new Cost(Rarity.Silver, 20)), new Rod("end", "End", 30, 750, 9, 7, new Cost(Rarity.Silver, 28)), new Rod("sculk", "Sculk", 35, 1000, 11, 9, new Cost(Rarity.Gold, 12)), new Rod("ice", "Ice", 40, 1300, 13, 11, new Cost(Rarity.Gold, 16)), new Rod("nether", "Nether", 45, 1650, 15, 13, new Cost(Rarity.Gold, 23)), new Rod("amethyst", "Amethyst", 50, 2050, 17, 15, new Cost(Rarity.Gold, 30)), new Rod("magma", "Magma", 55, 2550, 19, 17, new Cost(Rarity.Diamond, 7)), new Rod("gemstone", "Gemstone", 60, 3150, 21, 19, new Cost(Rarity.Diamond, 10)), new Rod("slime", "Slime", 65, 3850, 23, 21, new Cost(Rarity.Diamond, 14)), new Rod("molten", "Molten", 70, 4650, 25, 23, new Cost(Rarity.Diamond, 19)), new Rod("prismarine", "Prismarine", 80, 5650, 28, 24, new Cost(Rarity.Diamond, 24), new Cost(Rarity.Platinum, 5)), new Rod("coral", "Coral", 90, 7000, 32, 25, new Cost(Rarity.Diamond, 30), new Cost(Rarity.Platinum, 8), new Cost(Rarity.Mythical, 2)));
    private static final List<Integer> ROD_SLOTS = List.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 30, 32);
    private final PyroFishingPro pyro;
    private final NamespacedKey ownerKey;
    private final NamespacedKey tierKey;
    private final NamespacedKey castTierKey;
    private final NamespacedKey fishTierKey;
    private final NamespacedKey fishNumberKey;

    FishingRodProgression(JavaPlugin javaPlugin, PyroFishingPro pyroFishingPro) {
        this.pyro = pyroFishingPro;
        this.ownerKey = new NamespacedKey((Plugin)javaPlugin, "rod_owner");
        this.tierKey = new NamespacedKey((Plugin)javaPlugin, "rod_tier");
        this.castTierKey = new NamespacedKey((Plugin)javaPlugin, "cast_rod_tier");
        this.fishTierKey = new NamespacedKey((Plugin)pyroFishingPro, "tier");
        this.fishNumberKey = new NamespacedKey((Plugin)pyroFishingPro, "fishnumber");
    }

    private int tier(ItemStack itemStack, Player player) {
        if (itemStack.getType() != Material.FISHING_ROD) {
            return -1;
        }
        ItemMeta itemMeta = itemStack.getItemMeta();
        PersistentDataContainer persistentDataContainer = itemMeta.getPersistentDataContainer();
        String string = (String)persistentDataContainer.get(this.ownerKey, PersistentDataType.STRING);
        if (string == null) {
            return !itemMeta.hasItemModel() || NamespacedKey.minecraft((String)"fishing_rod").equals((Object)itemMeta.getItemModel()) ? 0 : -1;
        }
        if (!string.equals(player.getUniqueId().toString())) {
            return -1;
        }
        int n = (Integer)persistentDataContainer.getOrDefault(this.tierKey, PersistentDataType.INTEGER, (Object)-1);
        if (n <= 0 || n > RODS.size()) {
            return -1;
        }
        for (int i = 0; i < RODS.size(); ++i) {
            if (!RODS.get(i).model().equals((Object)itemMeta.getItemModel())) continue;
            return i + 1;
        }
        return -1;
    }

    double speed(PlayerFishEvent playerFishEvent, ItemStack itemStack) {
        int n = this.tier(itemStack, playerFishEvent.getPlayer());
        if (n <= 0) {
            return 1.0;
        }
        FishingRodProgression.updateBonusLore(itemStack, RODS.get(n - 1));
        playerFishEvent.getHook().getPersistentDataContainer().set(this.castTierKey, PersistentDataType.INTEGER, (Object)n);
        return (double)(100 - RODS.get(n - 1).speed()) / 100.0;
    }

    double luck(PlayerFishEvent playerFishEvent, ItemStack itemStack) {
        int n = this.tier(itemStack, playerFishEvent.getPlayer());
        if (n <= 0 || n != (Integer)playerFishEvent.getHook().getPersistentDataContainer().getOrDefault(this.castTierKey, PersistentDataType.INTEGER, (Object)0)) {
            return 1.0;
        }
        return (double)(100 + RODS.get(n - 1).luck()) / 100.0;
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Run this command in game to open the fishing rod menu.");
            return true;
        }
        Player player = (Player)commandSender;
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("upgrade")) {
            this.tryUpgrade(player);
        } else if (stringArray.length == 0 || stringArray.length == 1 && stringArray[0].equalsIgnoreCase("list")) {
            ItemStack itemStack = player.getInventory().getItemInMainHand();
            int n = this.tier(itemStack, player);
            if (n > 0) {
                FishingRodProgression.updateBonusLore(itemStack, RODS.get(n - 1));
            }
            RodMenu rodMenu = new RodMenu();
            this.renderMenu(player, rodMenu.getInventory());
            player.openInventory(rodMenu.getInventory());
        } else {
            player.sendMessage(FishingRodProgression.text("Use /fishingrods, /fishingrods list, or /fishingrods upgrade.", NamedTextColor.YELLOW));
        }
        return true;
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void openFishRodAlias(PlayerCommandPreprocessEvent playerCommandPreprocessEvent) {
        if (!playerCommandPreprocessEvent.getMessage().equalsIgnoreCase("/fish rod")) {
            return;
        }
        playerCommandPreprocessEvent.setCancelled(true);
        playerCommandPreprocessEvent.getPlayer().performCommand("bmsfishingbaits:fishingrods");
    }

    private void renderMenu(Player player, Inventory inventory) {
        c c2 = this.pyro.b().a(player);
        int n = c2.c();
        int n2 = c2.b().a();
        int n3 = this.tier(player.getInventory().getItemInMainHand(), player);
        ItemStack[] itemStackArray = player.getInventory().getStorageContents();
        ItemStack itemStack = new ItemStack(Material.BOOK);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(FishingRodProgression.text("Fishing level " + n, NamedTextColor.AQUA));
        itemMeta.lore(List.of(FishingRodProgression.text("Hold your previous rod and left-click the next upgrade.", NamedTextColor.GRAY), FishingRodProgression.text("Lifetime custom catches count toward every milestone.", NamedTextColor.GRAY), FishingRodProgression.text("Upgrade fish are taken from your inventory.", NamedTextColor.GRAY), FishingRodProgression.text("If several prices are listed, only one is charged.", NamedTextColor.GRAY)));
        itemStack.setItemMeta(itemMeta);
        inventory.setItem(4, itemStack);
        for (int i = 0; i < RODS.size(); ++i) {
            Rod rod = RODS.get(i);
            ItemStack itemStack2 = new ItemStack(Material.FISHING_ROD);
            ItemMeta itemMeta2 = itemStack2.getItemMeta();
            itemMeta2.setItemModel(rod.model());
            itemMeta2.setHideTooltip(false);
            itemMeta2.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ATTRIBUTES});
            itemMeta2.displayName(FishingRodProgression.text(rod.name() + " Fishing Rod", NamedTextColor.AQUA));
            ArrayList<Object> arrayList = new ArrayList<Object>();
            arrayList.add(FishingRodProgression.text(rod.speed() + "% shorter bite wait", NamedTextColor.GREEN));
            if (rod.luck() > 0) {
                arrayList.add(FishingRodProgression.text("+" + rod.luck() + "% base Silver and Gold odds", NamedTextColor.GREEN));
            }
            arrayList.add(Component.empty());
            arrayList.add(FishingRodProgression.requirement("Fishing level " + n + " / " + rod.level(), n >= rod.level()));
            arrayList.add(FishingRodProgression.requirement("Lifetime custom catches " + n2 + " / " + rod.catches(), n2 >= rod.catches()));
            arrayList.add(FishingRodProgression.requirement("Hold " + FishingRodProgression.previousRod(i), n3 == i));
            if (rod.costs().length > 1) {
                arrayList.add(FishingRodProgression.text("Any one of these fish costs", NamedTextColor.GRAY));
            }
            for (Cost cost : rod.costs()) {
                int n4 = this.countFish(itemStackArray, cost);
                arrayList.add(FishingRodProgression.requirement(String.valueOf((Object)cost.rarity()) + " fish " + n4 + " / " + cost.count(), n4 >= cost.count()));
            }
            arrayList.add(Component.empty());
            if (n3 == i + 1) {
                arrayList.add(FishingRodProgression.text("Currently held", NamedTextColor.AQUA));
                itemMeta2.setEnchantmentGlintOverride(Boolean.valueOf(true));
            } else if (n3 == i && n >= rod.level() && n2 >= rod.catches() && this.affordable(rod, itemStackArray) != null) {
                arrayList.add(FishingRodProgression.text("Left-click to upgrade", NamedTextColor.GREEN));
            } else {
                arrayList.add(FishingRodProgression.text("Upgrade locked", NamedTextColor.GRAY));
            }
            itemMeta2.lore(arrayList);
            itemStack2.setItemMeta(itemMeta2);
            inventory.setItem(ROD_SLOTS.get(i).intValue(), itemStack2);
        }
    }

    @EventHandler
    public void clickMenu(InventoryClickEvent inventoryClickEvent) {
        HumanEntity humanEntity;
        Inventory inventory = inventoryClickEvent.getView().getTopInventory();
        if (!(inventory.getHolder(false) instanceof RodMenu) || !((humanEntity = inventoryClickEvent.getWhoClicked()) instanceof Player)) {
            return;
        }
        Player player = (Player)humanEntity;
        inventoryClickEvent.setCancelled(true);
        if (inventoryClickEvent.getClick() != ClickType.LEFT) {
            return;
        }
        int n = ROD_SLOTS.indexOf(inventoryClickEvent.getRawSlot());
        if (n < 0) {
            return;
        }
        int n2 = this.tier(player.getInventory().getItemInMainHand(), player);
        if (n2 == n) {
            this.tryUpgrade(player);
        } else if (n2 != n + 1) {
            player.sendMessage(FishingRodProgression.text("Hold " + FishingRodProgression.previousRod(n) + " to unlock this upgrade.", NamedTextColor.YELLOW));
        }
        this.renderMenu(player, inventory);
    }

    @EventHandler
    public void dragMenu(InventoryDragEvent inventoryDragEvent) {
        if (inventoryDragEvent.getView().getTopInventory().getHolder(false) instanceof RodMenu) {
            inventoryDragEvent.setCancelled(true);
        }
    }

    private static String previousRod(int n) {
        return n == 0 ? "a vanilla fishing rod" : "your " + RODS.get(n - 1).name() + " Fishing Rod";
    }

    private void tryUpgrade(Player player) {
        PlayerInventory playerInventory = player.getInventory();
        ItemStack itemStack = playerInventory.getItemInMainHand();
        int n = this.tier(itemStack, player);
        if (n < 0 || itemStack.getAmount() != 1) {
            player.sendMessage(FishingRodProgression.text("Hold one vanilla fishing rod or your own BMS progression rod.", NamedTextColor.YELLOW));
            return;
        }
        if (n == RODS.size()) {
            player.sendMessage(FishingRodProgression.text("Your Coral Fishing Rod is the final upgrade.", NamedTextColor.AQUA));
            return;
        }
        Rod rod = RODS.get(n);
        c c2 = this.pyro.b().a(player);
        int n2 = c2.c();
        if (n2 < rod.level()) {
            player.sendMessage(FishingRodProgression.text("Reach fishing level " + rod.level() + " to unlock the " + rod.name() + " Fishing Rod. Your level is " + n2 + ".", NamedTextColor.YELLOW));
            return;
        }
        int n3 = c2.b().a();
        if (n3 < rod.catches()) {
            player.sendMessage(FishingRodProgression.text("Catch " + rod.catches() + " custom fish to unlock the " + rod.name() + " Fishing Rod. Your total is " + n3 + ".", NamedTextColor.YELLOW));
            return;
        }
        ItemStack[] itemStackArray = playerInventory.getStorageContents();
        Cost cost = this.affordable(rod, itemStackArray);
        if (cost == null) {
            List<String> list = Arrays.stream(rod.costs()).map(Cost::description).toList();
            player.sendMessage(FishingRodProgression.text("This upgrade requires " + String.join((CharSequence)" or ", list) + " in your inventory.", NamedTextColor.YELLOW));
            return;
        }
        int n4 = cost.count();
        for (int i = 0; i < itemStackArray.length && n4 > 0; ++i) {
            ItemStack itemStack2 = itemStackArray[i];
            if (!this.matches(itemStack2, cost)) continue;
            int n5 = Math.min(n4, itemStack2.getAmount());
            int n6 = itemStack2.getAmount() - n5;
            itemStackArray[i] = n6 == 0 ? null : itemStack2.asQuantity(n6);
            n4 -= n5;
        }
        itemStackArray[playerInventory.getHeldItemSlot()] = this.upgrade(itemStack, player.getUniqueId(), n, rod);
        playerInventory.setStorageContents(itemStackArray);
        player.sendMessage(FishingRodProgression.text("Upgraded to " + rod.name() + " Fishing Rod for " + cost.description() + ". " + rod.bonuses() + ".", NamedTextColor.GREEN));
    }

    private Cost affordable(Rod rod, ItemStack[] itemStackArray) {
        for (Cost cost : rod.costs()) {
            if (this.countFish(itemStackArray, cost) < cost.count()) continue;
            return cost;
        }
        return null;
    }

    private int countFish(ItemStack[] itemStackArray, Cost cost) {
        int n = 0;
        for (ItemStack itemStack : itemStackArray) {
            if (!this.matches(itemStack, cost)) continue;
            n += itemStack.getAmount();
        }
        return n;
    }

    private boolean matches(ItemStack itemStack, Cost cost) {
        if (itemStack == null || itemStack.getType() == Material.FISHING_ROD || !itemStack.hasItemMeta()) {
            return false;
        }
        PersistentDataContainer persistentDataContainer = itemStack.getItemMeta().getPersistentDataContainer();
        return persistentDataContainer.has(this.fishNumberKey, PersistentDataType.INTEGER) && cost.rarity().name().equalsIgnoreCase((String)persistentDataContainer.get(this.fishTierKey, PersistentDataType.STRING));
    }

    private static Component requirement(String string, boolean bl) {
        return FishingRodProgression.text(string, bl ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
    }

    private static Component text(String string, NamedTextColor namedTextColor) {
        return Component.text((String)string, (TextColor)namedTextColor).decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack upgrade(ItemStack itemStack, UUID uUID, int n, Rod rod) {
        ItemStack itemStack2 = itemStack.clone();
        ItemMeta itemMeta = itemStack2.getItemMeta();
        PersistentDataContainer persistentDataContainer = itemMeta.getPersistentDataContainer();
        persistentDataContainer.set(this.ownerKey, PersistentDataType.STRING, (Object)uUID.toString());
        persistentDataContainer.set(this.tierKey, PersistentDataType.INTEGER, (Object)(n + 1));
        itemMeta.setItemModel(rod.model());
        itemMeta.displayName(Component.text((String)(rod.name() + " Fishing Rod"), (TextColor)NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        itemStack2.setItemMeta(itemMeta);
        FishingRodProgression.updateBonusLore(itemStack2, rod);
        return itemStack2;
    }

    private static void updateBonusLore(ItemStack itemStack, Rod rod) {
        ItemMeta itemMeta = itemStack.getItemMeta();
        List list = itemMeta.lore();
        Component component2 = FishingRodProgression.bonusLine(rod);
        if (list != null && !list.isEmpty() && ((Component)list.getFirst()).equals((Object)component2)) {
            return;
        }
        ArrayList<Component> arrayList = list == null ? new ArrayList<Component>() : new ArrayList(list);
        arrayList.removeIf(component -> {
            TextComponent textComponent;
            return component instanceof TextComponent && (textComponent = (TextComponent)component).content().startsWith("Rod bonus \u00b7 ");
        });
        arrayList.addFirst(component2);
        itemMeta.lore(arrayList);
        itemStack.setItemMeta(itemMeta);
    }

    private static Component bonusLine(Rod rod) {
        return Component.text((String)("Rod bonus \u00b7 " + rod.bonuses()), (TextColor)NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        return stringArray.length == 1 ? List.of("list", "upgrade").stream().filter(string -> string.startsWith(stringArray[0])).toList() : List.of();
    }

    private record Rod(String id, String name, int level, int catches, int speed, int luck, Cost[] costs) {
        NamespacedKey model() {
            return new NamespacedKey("bms_fishing_gear", this.id + "_fishing_rod");
        }

        String bonuses() {
            return this.speed + "% shorter bite wait" + (String)(this.luck == 0 ? "" : ", +" + this.luck + "% base Silver and Gold odds");
        }
    }

    private static final class RodMenu
    implements InventoryHolder {
        private final Inventory inventory = Bukkit.createInventory((InventoryHolder)this, (int)45, (Component)Component.text((String)"BMS Fishing Rods", (TextColor)NamedTextColor.AQUA));

        private RodMenu() {
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }

    private record Cost(Rarity rarity, int count) {
        String description() {
            return this.count + " " + String.valueOf((Object)this.rarity) + " fish";
        }
    }

    private static enum Rarity {
        Bronze,
        Silver,
        Gold,
        Diamond,
        Platinum,
        Mythical;

    }
}

