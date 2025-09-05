package Akita.info.voteOut;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;

public class VoteManager {
    private final VoteOut plugin;
    private final Map<UUID, UUID> votes = new HashMap<>(); // 投票人 -> 被投票人
    private final Map<UUID, Integer> voteCount = new HashMap<>(); // 被投票人 -> 票数
    private boolean voting = false;

    public VoteManager(VoteOut plugin) {
        this.plugin = plugin;
    }

    public void startVoting() {
        voting = true;
        votes.clear();
        voteCount.clear();
        Bukkit.broadcastMessage("§e投票开始！使用 /vote 打开投票菜单。");
    }

    public void stopVoting() {
        voting = false;
        votes.clear();
        voteCount.clear();
        Bukkit.broadcastMessage("§e投票已结束。");
    }

    public boolean isVoting() {
        return voting;
    }

    public boolean hasVoted(Player voter) {
        return votes.containsKey(voter.getUniqueId());
    }

    public void castVote(Player voter, Player target) {
        if (!voting) {
            voter.sendMessage("§c当前没有进行中的投票。");
            return;
        }

        if (hasVoted(voter)) {
            voter.sendMessage("§c你已经投过票了！");
            return;
        }

        if (voter.equals(target)) {
            voter.sendMessage("§c你不能投自己！");
            return;
        }

        votes.put(voter.getUniqueId(), target.getUniqueId());
        voteCount.put(target.getUniqueId(), voteCount.getOrDefault(target.getUniqueId(), 0) + 1);

        Bukkit.broadcastMessage("§a" + voter.getName() + " 投票给了 " + target.getName());

        int count = voteCount.get(target.getUniqueId());
        if (count >= 3) {
            Bukkit.broadcastMessage("§c" + target.getName() + " 已经被投票淘汰！");
            target.setHealth(0.0); // 直接处死玩家
            stopVoting();
            return;
        }

        if (votes.size() >= Bukkit.getOnlinePlayers().size()) {
            Bukkit.broadcastMessage("§e所有人都投票完毕，没有玩家被淘汰，本轮投票无效！");
            stopVoting();
        }
    }
}
