package Akita.info.voteOut;

import org.bukkit.plugin.java.JavaPlugin;

public class VoteOut extends JavaPlugin {

    private static VoteManager voteManager;

    @Override
    public void onEnable() {
        voteManager = new VoteManager(this);
        getCommand("vote").setExecutor(new VoteCommand(voteManager));
        getServer().getPluginManager().registerEvents(new VoteListener(voteManager), this);
        getLogger().info("VoteOut 插件已启用！");
    }

    @Override
    public void onDisable() {
        getLogger().info("VoteOut 插件已卸载！");
    }

    public static VoteManager getVoteManager() {
        return voteManager;
    }
}
