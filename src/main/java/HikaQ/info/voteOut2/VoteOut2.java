package HikaQ.info.voteOut2;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.stream.Collectors;

public class VoteOut2 extends JavaPlugin implements Listener {

    // 投票状态
    private boolean voteActive = false;
    private final Map<UUID, UUID> voterChoice = new HashMap<>();  // voter -> target
    private final Map<UUID, Integer> tally = new HashMap<>();     // target -> votes
    private Inventory voteInventory;
    private BukkitRunnable countdownTask;
    private int secondsLeft = 20;

    private final String INVENTORY_TITLE = "§6Vote - 点击玩家头像投票";
    private final int TIMER_SLOT = 8;

    @Override
    public void onEnable() {
        getLogger().info("VotePlugin enabled");
        getServer().getPluginManager().registerEvents(this, this);

        // 确保有初始占位 inventory
        buildOrRefreshInventory();

        // 注意：下面这些 getCommand(...) 依赖 plugin.yml 中注册的命令 —— 请同时添加 plugin.yml（见下面）
        if (this.getCommand("givevoteitem") != null) {
            this.getCommand("givevoteitem").setExecutor((sender, command, label, args) -> {
                if (!sender.hasPermission("voteplugin.give")) {
                    sender.sendMessage("§c你没有权限。");
                    return true;
                }
                if (args.length < 1) {
                    sender.sendMessage("§e用法: /givevoteitem <player>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) {
                    sender.sendMessage("§c玩家不在线。");
                    return true;
                }
                target.getInventory().addItem(createOpenerItem());
                sender.sendMessage("§a已给予投票令牌给 " + target.getName());
                return true;
            });
        } else {
            getLogger().warning("命令 givevoteitem 未在 plugin.yml 注册，无法设置执行器。");
        }

        if (this.getCommand("givevoteclock") != null) {
            this.getCommand("givevoteclock").setExecutor((sender, command, label, args) -> {
                if (!sender.hasPermission("voteplugin.give")) {
                    sender.sendMessage("§c你没有权限。");
                    return true;
                }
                if (args.length < 1) {
                    sender.sendMessage("§e用法: /givevoteclock <player>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) {
                    sender.sendMessage("§c玩家不在线。");
                    return true;
                }
                target.getInventory().addItem(createStartVoteItem());
                sender.sendMessage("§a已给予投票开始钟给 " + target.getName());
                return true;
            });
        } else {
            getLogger().warning("命令 givevoteclock 未在 plugin.yml 注册，无法设置执行器。");
        }

        if (this.getCommand("startvote") != null) {
            this.getCommand("startvote").setExecutor((sender, command, label, args) -> {
                if (!sender.hasPermission("voteplugin.start")) {
                    sender.sendMessage("§c你没有权限。");
                    return true;
                }
                if (voteActive) {
                    sender.sendMessage("§e已有投票正在进行。");
                    return true;
                }
                startVoteSession();
                sender.sendMessage("§a已手动开始投票。");
                return true;
            });
        } else {
            getLogger().warning("命令 startvote 未在 plugin.yml 注册，无法设置执行器。");
        }
    }

    @Override
    public void onDisable() {
        getLogger().info("VotePlugin disabled");
        endVoteSession(false);
    }

    // 打开 GUI 的纸
    private ItemStack createOpenerItem() {
        ItemStack paper = new ItemStack(Material.PAPER);
        ItemMeta m = paper.getItemMeta();
        m.setDisplayName("§b投票令牌 §7(右键打开界面)");
        m.setLore(Arrays.asList("§7右键打开投票界面", "§7不会开始倒计时"));
        paper.setItemMeta(m);
        return paper;
    }

    // 开始投票倒计时的钟
    private ItemStack createStartVoteItem() {
        ItemStack clock = new ItemStack(Material.CLOCK);
        ItemMeta m = clock.getItemMeta();
        m.setDisplayName("§6开始投票");
        m.setLore(Collections.singletonList("§7右键开始 20 秒倒计时"));
        clock.setItemMeta(m);
        return clock;
    }

    @EventHandler
    public void onPlayerUseItem(PlayerInteractEvent e) {
        if (e.getItem() == null) return;
        ItemStack it = e.getItem();
        Player p = e.getPlayer();

        // 纸：只打开 GUI，不开始倒计时
        if (it.getType() == Material.PAPER && it.hasItemMeta()) {
            ItemMeta m = it.getItemMeta();
            if (m != null && m.hasDisplayName() && m.getDisplayName().contains("投票令牌")) {
                e.setCancelled(true);
                // 在打开 GUI 前刷新内容以反映当前 voteActive 状态（避免陈旧内容出现）
                buildOrRefreshInventory();
                p.openInventory(voteInventory);
                return;
            }
        }

        // 钟：开始倒计时
        if (it.getType() == Material.CLOCK && it.hasItemMeta()) {
            ItemMeta m = it.getItemMeta();
            if (m != null && m.hasDisplayName() && m.getDisplayName().contains("开始投票")) {
                e.setCancelled(true);
                if (!voteActive) {
                    startVoteSession();
                    Bukkit.broadcastMessage("§a" + p.getName() + " §e启动了投票计时！");
                } else {
                    p.sendMessage("§e投票已经开始。");
                }
            }
        }
    }

    // 构建或刷新 GUI（根据当前 voteActive 填充不同内容）
    private void buildOrRefreshInventory() {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        int size = Math.min(54, Math.max(9, ((online.size() + 8) / 9) * 9));

        if (voteInventory == null) {
            voteInventory = Bukkit.createInventory(null, size, INVENTORY_TITLE);
        } else {
            if (voteInventory.getSize() != size) {
                voteInventory = Bukkit.createInventory(null, size, INVENTORY_TITLE);
            } else {
                voteInventory.clear();
            }
        }

        if (voteActive) {
            // 添加玩家头像（可投票）
            for (Player target : online) {
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta sm = (SkullMeta) head.getItemMeta();
                if (sm == null) continue;
                sm.setOwningPlayer(target);
                sm.setDisplayName("§a" + target.getName());
                sm.setLore(Arrays.asList("§7票数: §c" + tally.getOrDefault(target.getUniqueId(), 0), "§7点击投票"));
                head.setItemMeta(sm);
                voteInventory.addItem(head);
            }
            // 显示倒计时
            ItemStack timer = new ItemStack(Material.CLOCK);
            ItemMeta tm = timer.getItemMeta();
            if (tm != null) {
                tm.setDisplayName("§e剩余时间: §c" + secondsLeft + " 秒");
                tm.setLore(Collections.singletonList("§7投票进行中"));
                timer.setItemMeta(tm);
                if (TIMER_SLOT < voteInventory.getSize()) voteInventory.setItem(TIMER_SLOT, timer);
            }
        } else {
            // 投票未开始或已结束：填充占位物品（防止看到或拿走玩家头像）
            ItemStack filler = new ItemStack(Material.BARRIER);
            ItemMeta fm = filler.getItemMeta();
            if (fm != null) {
                fm.setDisplayName("§c投票未进行");
                fm.setLore(Collections.singletonList("§7使用投票令牌打开界面。投票开始时界面会显示玩家列表。"));
                filler.setItemMeta(fm);
            }
            for (int i = 0; i < voteInventory.getSize(); i++) {
                voteInventory.setItem(i, filler);
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (e.getView() == null || e.getView().getTitle() == null) return;
        if (!e.getView().getTitle().equals(INVENTORY_TITLE)) return;

        // 不论是否投票进行中，都取消交互（阻止拿物品）
        e.setCancelled(true);

        // 若投票未进行，给点提示并返回
        if (!voteActive) {
            if (e.getWhoClicked() instanceof Player) {
                ((Player) e.getWhoClicked()).sendMessage("§e当前没有进行中的投票。");
            }
            return;
        }

        // 投票进行中：处理头像点击投票逻辑
        if (e.getClickedInventory() == null) return;
        if (!(e.getWhoClicked() instanceof Player)) return;
        Player voter = (Player) e.getWhoClicked();
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType() != Material.PLAYER_HEAD) return;

        SkullMeta sm = (SkullMeta) clicked.getItemMeta();
        if (sm == null || sm.getOwningPlayer() == null) return;
        OfflinePlayer targetOffline = sm.getOwningPlayer();
        if (targetOffline == null) return;

        UUID targetUUID = targetOffline.getUniqueId();
        UUID voterId = voter.getUniqueId();

        // 重复投同一个人无效
        UUID previous = voterChoice.get(voterId);
        if (previous != null && previous.equals(targetUUID)) {
            voter.sendMessage("§e你已经投过这个玩家。");
            return;
        }

        if (previous != null) {
            tally.put(previous, Math.max(0, tally.getOrDefault(previous, 1) - 1));
        }

        voterChoice.put(voterId, targetUUID);
        tally.put(targetUUID, tally.getOrDefault(targetUUID, 0) + 1);

        Bukkit.broadcastMessage("§e投票: §f" + voter.getName() + " §7-> §c" + targetOffline.getName());

        // 刷新 inventory 内容并同步给所有打开 GUI 的玩家
        buildOrRefreshInventory();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory() != null && p.getOpenInventory().getTitle() != null
                    && p.getOpenInventory().getTitle().equals(INVENTORY_TITLE)) {
                p.updateInventory();
            }
        }

        // 检查是否有人达成淘汰阈值
        if (tally.getOrDefault(targetUUID, 0) >= 3) {
            Player targetPlayer = Bukkit.getPlayer(targetUUID);
            eliminatePlayer(targetPlayer, "获得了3票");
            endVoteSession(true);
        }
    }

    private void eliminatePlayer(Player target, String reason) {
        if (target == null) return;
        try {
            target.setHealth(0.0);
        } catch (Throwable ignored) {}
        Bukkit.broadcastMessage("§4玩家 §c" + target.getName() + " §4被淘汰：§f" + reason);
    }

    private void startVoteSession() {
        if (voteActive) return;
        voteActive = true;
        voterChoice.clear();
        tally.clear();
        secondsLeft = 20;

        buildOrRefreshInventory();

        Bukkit.broadcastMessage("§6投票开始！§7持续 §e20 §7秒。");

        countdownTask = new BukkitRunnable() {
            @Override
            public void run() {
                secondsLeft--;
                if (secondsLeft <= 0) {
                    Bukkit.broadcastMessage("§e投票结束。");
                    endVoteSession(false);
                    cancel();
                    return;
                }
                buildOrRefreshInventory();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getOpenInventory() != null && p.getOpenInventory().getTitle() != null
                            && p.getOpenInventory().getTitle().equals(INVENTORY_TITLE)) {
                        p.updateInventory();
                    }
                }
            }
        };

        countdownTask.runTaskTimer(this, 20L, 20L);
    }

    private void endVoteSession(boolean endedByElimination) {
        if (!voteActive && !tally.isEmpty()) {
            // 如果已经不是投票状态但 tally 未清，强制清理（防御性）
            voterChoice.clear();
            tally.clear();
        }

        // 关闭所有打开该 GUI 的玩家的界面，防止玩家拿走物品
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory() != null && p.getOpenInventory().getTitle() != null
                    && p.getOpenInventory().getTitle().equals(INVENTORY_TITLE)) {
                p.closeInventory();
            }
        }

        voteActive = false;

        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }

        if (!endedByElimination) {
            if (tally.isEmpty()) {
                Bukkit.broadcastMessage("§e本次无人投票。");
            } else {
                int max = tally.values().stream().max(Integer::compareTo).orElse(0);

                List<UUID> topPlayers = tally.entrySet().stream()
                        .filter(e -> e.getValue() == max)
                        .map(Map.Entry::getKey)
                        .collect(Collectors.toList());

                if (topPlayers.size() == 1) {
                    OfflinePlayer winner = Bukkit.getOfflinePlayer(topPlayers.get(0));
                    Bukkit.broadcastMessage("§6投票结束，最高票： §c" + winner.getName() + " §7票数：§e" + max);
                } else {
                    String names = topPlayers.stream()
                            .map(u -> Bukkit.getOfflinePlayer(u).getName())
                            .collect(Collectors.joining("§7, §c"));
                    Bukkit.broadcastMessage("§6投票结束，多人并列最高票： §c" + names + " §7票数：§e" + max);
                }
            }
        }

        // 清理状态并把 GUI 换成占位（避免旧头像残留）
        voterChoice.clear();
        tally.clear();
        secondsLeft = 20;
        buildOrRefreshInventory();
    }
}
