package Akita.info.voteOut;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.meta.SkullMeta;

public class VoteListener implements Listener {
    private final VoteManager voteManager;

    public VoteListener(VoteManager voteManager) {
        this.voteManager = voteManager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().equals("§6投票菜单")) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player)) return;
        Player voter = (Player) event.getWhoClicked();

        if (event.getCurrentItem() == null || !(event.getCurrentItem().getItemMeta() instanceof SkullMeta)) return;

        SkullMeta meta = (SkullMeta) event.getCurrentItem().getItemMeta();
        if (meta.getOwningPlayer() == null) return;

        Player target = meta.getOwningPlayer().getPlayer();
        if (target == null) return;

        voteManager.castVote(voter, target);
        voter.closeInventory();
    }
}
