package Akita.info.voteOut;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

public class VoteCommand implements CommandExecutor {

    private final VoteManager voteManager;

    public VoteCommand(VoteManager voteManager) {
        this.voteManager = voteManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("玩家才能使用此命令！");
            return true;
        }

        Player player = (Player) sender;

        if (!voteManager.isVoting()) {
            voteManager.startVoting();
        }

        Inventory gui = Bukkit.createInventory(null, 54, "§6投票菜单");
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(player)) continue; // 不能投自己
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            meta.setOwningPlayer(target);
            meta.setDisplayName("§e" + target.getName());
            skull.setItemMeta(meta);
            gui.addItem(skull);
        }
        player.openInventory(gui);

        return true;
    }
}
