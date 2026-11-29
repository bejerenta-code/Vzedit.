package com.vz.vzedit;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VzEdit extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final int ITEM_SLOTS = 45;   // slots 0-44 para items
    private static final int SLOT_PREV = 45;
    private static final int SLOT_INFO = 49;
    private static final int SLOT_NEXT = 53;
    private static final String PREFIX = "&8[&bVzEdit&8] &7";
    private static final Pattern HEX_CODE = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern HEX_PLAIN = Pattern.compile("^#?([A-Fa-f0-9]{6})$");

    private final Map<Integer, Inventory> pages = new HashMap<>();
    private int maxPages;
    private String titleFormat;
    private File dataFile;
    private boolean reloading = false;

    /** Holder para identificar nuestros inventarios */
    public static class VzHolder implements InventoryHolder {
        private final int page;
        private Inventory inventory;

        public VzHolder(int page) { this.page = page; }
        public int getPage() { return page; }
        public void setInventory(Inventory inv) { this.inventory = inv; }
        @Override public Inventory getInventory() { return inventory; }
    }

    // ------------------------------------------------------------------
    // Ciclo de vida
    // ------------------------------------------------------------------

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        loadAll();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("vzedit").setExecutor(this);
        getCommand("vzedit").setTabCompleter(this);
        getLogger().info("VzEdit activado con " + maxPages + " páginas.");
    }

    @Override
    public void onDisable() {
        if (!reloading) saveAll();
    }

    private void loadAll() {
        reloadConfig();
        maxPages = Math.max(1, getConfig().getInt("pages", 10));
        titleFormat = getConfig().getString("title", "&8VzEdit &7- Página &f%page%&7/&f%max%");

        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        pages.clear();

        for (int p = 1; p <= maxPages; p++) {
            VzHolder holder = new VzHolder(p);
            String title = colorize(titleFormat.replace("%page%", String.valueOf(p))
                    .replace("%max%", String.valueOf(maxPages)));
            Inventory inv = Bukkit.createInventory(holder, 54, title);
            holder.setInventory(inv);

            buildNavigation(inv, p);

            for (int i = 0; i < ITEM_SLOTS; i++) {
                ItemStack it = data.getItemStack("pages." + p + "." + i);
                if (it != null && it.getType() != Material.AIR) inv.setItem(i, it);
            }
            pages.put(p, inv);
        }
    }

    private void saveAll() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<Integer, Inventory> e : pages.entrySet()) {
            for (int i = 0; i < ITEM_SLOTS; i++) {
                ItemStack it = e.getValue().getItem(i);
                if (it != null && it.getType() != Material.AIR) {
                    y.set("pages." + e.getKey() + "." + i, it);
                }
            }
        }
        try {
            if (!getDataFolder().exists()) getDataFolder().mkdirs();
            y.save(dataFile);
        } catch (IOException ex) {
            getLogger().severe("No se pudo guardar data.yml: " + ex.getMessage());
        }
    }

    private void scheduleSave() {
        Bukkit.getScheduler().runTask(this, () -> { if (!reloading) saveAll(); });
    }

    // ------------------------------------------------------------------
    // Navegación (fila inferior)
    // ------------------------------------------------------------------

    private void buildNavigation(Inventory inv, int page) {
        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = ITEM_SLOTS; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(SLOT_PREV, page > 1
                ? named(Material.ARROW, "&e« Página anterior")
                : filler);
        inv.setItem(SLOT_INFO, named(Material.PAPER, "&bPágina &f" + page + "&7/&f" + maxPages));
        inv.setItem(SLOT_NEXT, page < maxPages
                ? named(Material.ARROW, "&ePágina siguiente »")
                : filler);
    }

    private ItemStack named(Material m, String name) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(colorize(name));
        it.setItemMeta(meta);
        return it;
    }

    // ------------------------------------------------------------------
    // Eventos
    // ------------------------------------------------------------------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof VzHolder)) return;
        VzHolder holder = (VzHolder) top.getHolder();

        // Evita que "doble click" recoja los paneles de la barra inferior
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true);
            return;
        }

        int raw = e.getRawSlot();
        if (raw >= ITEM_SLOTS && raw < 54) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player)) return;
            Player player = (Player) e.getWhoClicked();
            int target = -1;
            if (raw == SLOT_PREV && holder.getPage() > 1) target = holder.getPage() - 1;
            if (raw == SLOT_NEXT && holder.getPage() < maxPages) target = holder.getPage() + 1;
            if (target != -1) {
                final int t = target;
                Bukkit.getScheduler().runTask(this, () -> player.openInventory(pages.get(t)));
            }
            return;
        }

        // Click permitido -> guardar después de que se aplique el cambio
        scheduleSave();
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof VzHolder)) return;
        for (int raw : e.getRawSlots()) {
            if (raw >= ITEM_SLOTS && raw < 54) {
                e.setCancelled(true);
                return;
            }
        }
        scheduleSave();
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof VzHolder && !reloading) {
            scheduleSave();
        }
    }

    // ------------------------------------------------------------------
    // Comandos
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            help(sender);
            return true;
        }

        String sub = a[0].toLowerCase();

        switch (sub) {
            case "open": {
                if (!(sender instanceof Player)) { msg(sender, "&cSolo jugadores pueden abrir el cofre."); return true; }
                if (!sender.hasPermission("vzedit.use")) { msg(sender, "&cNo tienes permiso."); return true; }
                int page = 1;
                if (a.length > 1) {
                    Integer n = parseInt(a[1]);
                    if (n == null || n < 1 || n > maxPages) { msg(sender, "&cPágina inválida (1-" + maxPages + ")."); return true; }
                    page = n;
                }
                ((Player) sender).openInventory(pages.get(page));
                return true;
            }

            case "list": {
                if (!admin(sender)) return true;
                int page = 1;
                if (a.length > 1) {
                    Integer n = parseInt(a[1]);
                    if (n == null || n < 1 || n > maxPages) { msg(sender, "&cPágina inválida (1-" + maxPages + ")."); return true; }
                    page = n;
                }
                Inventory inv = pages.get(page);
                msg(sender, "&bItems de la página &f" + page + "&b:");
                int count = 0;
                for (int i = 0; i < ITEM_SLOTS; i++) {
                    ItemStack it = inv.getItem(i);
                    if (it == null || it.getType() == Material.AIR) continue;
                    ItemMeta meta = it.getItemMeta();
                    String name = (meta != null && meta.hasDisplayName()) ? meta.getDisplayName() : "(sin nombre)";
                    int lore = (meta != null && meta.hasLore()) ? meta.getLore().size() : 0;
                    sender.sendMessage(ChatColor.GRAY + " slot " + ChatColor.WHITE + (i + 1) + ChatColor.GRAY
                            + " | " + it.getType() + " x" + it.getAmount() + " | " + ChatColor.RESET + name
                            + ChatColor.GRAY + " | lore: " + lore + " líneas");
                    count++;
                }
                if (count == 0) msg(sender, "&7(vacía)");
                return true;
            }

            case "setname": {
                if (!admin(sender)) return true;
                if (a.length < 4) { msg(sender, "&cUso: /vzedit setname <página> <slot> <nombre...>"); return true; }
                Target t = target(sender, a);
                if (t == null) return true;
                String name = String.join(" ", Arrays.copyOfRange(a, 3, a.length));
                ItemMeta meta = t.item.getItemMeta();
                meta.setDisplayName(ChatColor.RESET + colorize(name));
                t.item.setItemMeta(meta);
                finishEdit(sender, t, "Nombre actualizado.");
                return true;
            }

            case "setlore": {
                if (!admin(sender)) return true;
                if (a.length < 4) { msg(sender, "&cUso: /vzedit setlore <página> <slot> <línea1 | línea2 | ...>"); return true; }
                Target t = target(sender, a);
                if (t == null) return true;
                String raw = String.join(" ", Arrays.copyOfRange(a, 3, a.length));
                List<String> lore = new ArrayList<>();
                for (String line : raw.split("\\|")) {
                    lore.add(ChatColor.RESET + colorize(line.trim()));
                }
                ItemMeta meta = t.item.getItemMeta();
                meta.setLore(lore);
                t.item.setItemMeta(meta);
                finishEdit(sender, t, "Lore actualizado (" + lore.size() + " líneas).");
                return true;
            }

            case "addlore": {
                if (!admin(sender)) return true;
                if (a.length < 4) { msg(sender, "&cUso: /vzedit addlore <página> <slot> <línea>"); return true; }
                Target t = target(sender, a);
                if (t == null) return true;
                String line = String.join(" ", Arrays.copyOfRange(a, 3, a.length));
                ItemMeta meta = t.item.getItemMeta();
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add(ChatColor.RESET + colorize(line));
                meta.setLore(lore);
                t.item.setItemMeta(meta);
                finishEdit(sender, t, "Línea añadida.");
                return true;
            }

            case "clearlore": {
                if (!admin(sender)) return true;
                if (a.length < 3) { msg(sender, "&cUso: /vzedit clearlore <página> <slot>"); return true; }
                Target t = target(sender, a);
                if (t == null) return true;
                ItemMeta meta = t.item.getItemMeta();
                meta.setLore(null);
                t.item.setItemMeta(meta);
                finishEdit(sender, t, "Lore borrado.");
                return true;
            }

            case "color": {
                if (!admin(sender)) return true;
                if (a.length < 4) {
                    msg(sender, "&cUso: /vzedit color <página> <slot> <#hex> [lore|name|all]");
                    return true;
                }
                Target t = target(sender, a);
                if (t == null) return true;
                ChatColor color = parseHex(a[3]);
                if (color == null) { msg(sender, "&cColor inválido. Usa formato HTML: #FF0000"); return true; }
                String mode = a.length > 4 ? a[4].toLowerCase() : "lore";
                if (!mode.equals("lore") && !mode.equals("name") && !mode.equals("all")) {
                    msg(sender, "&cModo inválido. Usa: lore, name o all"); return true;
                }
                applyColor(t.item, color, mode);
                finishEdit(sender, t, "Color " + a[3] + " aplicado (" + mode + ").");
                return true;
            }

            case "colorpage": {
                if (!admin(sender)) return true;
                if (a.length < 3) {
                    msg(sender, "&cUso: /vzedit colorpage <página> <#hex> [lore|name|all]");
                    return true;
                }
                Integer page = parseInt(a[1]);
                if (page == null || page < 1 || page > maxPages) { msg(sender, "&cPágina inválida (1-" + maxPages + ")."); return true; }
                ChatColor color = parseHex(a[2]);
                if (color == null) { msg(sender, "&cColor inválido. Usa formato HTML: #FF0000"); return true; }
                String mode = a.length > 3 ? a[3].toLowerCase() : "lore";
                if (!mode.equals("lore") && !mode.equals("name") && !mode.equals("all")) {
                    msg(sender, "&cModo inválido. Usa: lore, name o all"); return true;
                }
                Inventory inv = pages.get(page);
                int n = 0;
                for (int i = 0; i < ITEM_SLOTS; i++) {
                    ItemStack it = inv.getItem(i);
                    if (it == null || it.getType() == Material.AIR) continue;
                    applyColor(it, color, mode);
                    inv.setItem(i, it);
                    n++;
                }
                saveAll();
                msg(sender, "&aColor aplicado a &f" + n + "&a items de la página " + page + ".");
                return true;
            }

            case "reload": {
                if (!admin(sender)) return true;
                reloading = true;
                try {
                    for (Inventory inv : new ArrayList<>(pages.values())) {
                        for (org.bukkit.entity.HumanEntity v : new ArrayList<>(inv.getViewers())) v.closeInventory();
                    }
                    loadAll();
                } finally {
                    reloading = false;
                }
                msg(sender, "&aVzEdit recargado (config + data.yml).");
                return true;
            }

            default:
                help(sender);
                return true;
        }
    }

    private void help(CommandSender s) {
        msg(s, "&bComandos de VzEdit:");
        String[] lines = {
                "/vzedit open [página] &8- &7Abre el cofre",
                "/vzedit list [página] &8- &7Lista los items",
                "/vzedit setname <pág> <slot> <nombre> &8- &7Cambia el nombre",
                "/vzedit setlore <pág> <slot> <l1 | l2 | ...> &8- &7Reemplaza el lore",
                "/vzedit addlore <pág> <slot> <línea> &8- &7Añade una línea",
                "/vzedit clearlore <pág> <slot> &8- &7Borra el lore",
                "/vzedit color <pág> <slot> <#hex> [lore|name|all] &8- &7Pinta todo",
                "/vzedit colorpage <pág> <#hex> [lore|name|all] &8- &7Pinta toda la página",
                "/vzedit reload &8- &7Recarga config y data.yml"
        };
        for (String l : lines) s.sendMessage(colorize("&e" + l));
        s.sendMessage(colorize("&7Colores: &f&&c &7y hex &f&&#FF5500&7. Slot: 1-45."));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static class Target {
        int page, slot;       // slot 0-44
        ItemStack item;
        Inventory inv;
    }

    private Target target(CommandSender sender, String[] a) {
        if (a.length < 3) { msg(sender, "&cFaltan argumentos."); return null; }
        Integer page = parseInt(a[1]);
        Integer slot = parseInt(a[2]);
        if (page == null || page < 1 || page > maxPages) { msg(sender, "&cPágina inválida (1-" + maxPages + ")."); return null; }
        if (slot == null || slot < 1 || slot > ITEM_SLOTS) { msg(sender, "&cSlot inválido (1-" + ITEM_SLOTS + ")."); return null; }
        Inventory inv = pages.get(page);
        ItemStack it = inv.getItem(slot - 1);
        if (it == null || it.getType() == Material.AIR) { msg(sender, "&cNo hay ningún item en la página " + page + ", slot " + slot + "."); return null; }
        Target t = new Target();
        t.page = page; t.slot = slot - 1; t.item = it; t.inv = inv;
        return t;
    }

    private void finishEdit(CommandSender sender, Target t, String message) {
        t.inv.setItem(t.slot, t.item);
        saveAll();
        msg(sender, "&a" + message);
    }

    private void applyColor(ItemStack item, ChatColor color, String mode) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        if ((mode.equals("lore") || mode.equals("all")) && meta.hasLore()) {
            List<String> out = new ArrayList<>();
            for (String line : meta.getLore()) {
                out.add(ChatColor.RESET.toString() + color + ChatColor.stripColor(line));
            }
            meta.setLore(out);
        }
        if ((mode.equals("name") || mode.equals("all")) && meta.hasDisplayName()) {
            meta.setDisplayName(ChatColor.RESET.toString() + color + ChatColor.stripColor(meta.getDisplayName()));
        }
        item.setItemMeta(meta);
    }

    private ChatColor parseHex(String input) {
        Matcher m = HEX_PLAIN.matcher(input.replace("&", ""));
        if (!m.matches()) return null;
        try {
            return ChatColor.of("#" + m.group(1));
        } catch (Exception ex) {
            return null;
        }
    }

    private Integer parseInt(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return null; }
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("vzedit.admin")) return true;
        msg(s, "&cNo tienes permiso.");
        return false;
    }

    private void msg(CommandSender s, String text) {
        s.sendMessage(colorize(PREFIX + text));
    }

    /** Soporta &c y también &#RRGGBB */
    public static String colorize(String text) {
        Matcher m = HEX_CODE.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(ChatColor.of("#" + m.group(1)).toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    // ------------------------------------------------------------------
    // Tab complete
    // ------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            for (String s : new String[]{"open", "list", "setname", "setlore", "addlore", "clearlore", "color", "colorpage", "reload"}) {
                if (s.startsWith(a[0].toLowerCase())) out.add(s);
            }
        } else if (a.length == 5 && a[0].equalsIgnoreCase("color")) {
            for (String s : new String[]{"lore", "name", "all"}) if (s.startsWith(a[4].toLowerCase())) out.add(s);
        } else if (a.length == 4 && a[0].equalsIgnoreCase("colorpage")) {
            for (String s : new String[]{"lore", "name", "all"}) if (s.startsWith(a[3].toLowerCase())) out.add(s);
        }
        return out;
    }
}
