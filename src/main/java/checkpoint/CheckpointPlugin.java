package checkpoint;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.block.BlockPressurePlateBase;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.Listener;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.event.player.PlayerRespawnEvent;
import cn.nukkit.level.Level;
import cn.nukkit.level.Location;
import cn.nukkit.level.Sound;
import cn.nukkit.network.protocol.types.SpawnPointType;
import cn.nukkit.plugin.PluginBase;
import it.unimi.dsi.fastutil.Pair;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CheckpointPlugin extends PluginBase implements Listener {

    // چک‌پوینت هر بازیکن، فقط توی حافظه (با خروج از سرور پاک می‌شه)
    private final Map<UUID, Location> checkpoints = new HashMap<>();

    // پلیت‌های ثبت‌شده به شکل "x,y,z"
    private final Set<String> plates = new HashSet<>();

    private String parkourWorld = "";
    private String message = "§e§lچک پوینت سیو شد";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        parkourWorld = getConfig().getString("parkour-world", "");
        message = getConfig().getString("message", message);
        plates.addAll(getConfig().getStringList("plates"));
        getServer().getPluginManager().registerEvents(this, this);

        if (parkourWorld.isEmpty()) {
            getLogger().warning("parkour-world توی config.yml تنظیم نشده؛ پلاگین هیچ جهانی رو فعال نمی‌کنه.");
        }
        getLogger().info("Checkpoint enabled. World: " + parkourWorld + " | plates: " + plates.size());
    }

    private String key(Block b) {
        return b.getFloorX() + "," + b.getFloorY() + "," + b.getFloorZ();
    }

    private void savePlates() {
        getConfig().set("plates", new ArrayList<>(plates));
        getConfig().save();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("checkpoint")) return false;

        if (!sender.isOp()) {
            sender.sendMessage("§cفقط ادمین می‌تونه از این دستور استفاده کنه.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("§e/checkpoint add | remove | list | clear");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "list": {
                sender.sendMessage("§eتعداد پلیت‌ها: " + plates.size());
                for (String p : plates) sender.sendMessage("§7- " + p);
                return true;
            }
            case "clear": {
                plates.clear();
                savePlates();
                sender.sendMessage("§aهمه‌ی پلیت‌ها پاک شدن.");
                return true;
            }
            case "add":
            case "remove": {
                if (!(sender instanceof Player)) {
                    sender.sendMessage("§cاین دستور رو باید توی بازی بزنی.");
                    return true;
                }
                Player player = (Player) sender;
                Block block = player.getLevel().getBlock(player.getPosition().floor());
                if (!(block instanceof BlockPressurePlateBase)) {
                    sender.sendMessage("§cروی پلیت فشاری وایستا و دوباره بزن.");
                    return true;
                }
                String k = key(block);
                if (args[0].equalsIgnoreCase("add")) {
                    plates.add(k);
                    // اگه جهان تنظیم نشده بود، جهان فعلی رو ثبت کن
                    if (parkourWorld.isEmpty()) {
                        parkourWorld = player.getLevel().getName();
                        getConfig().set("parkour-world", parkourWorld);
                    }
                    savePlates();
                    sender.sendMessage("§aپلیت ثبت شد: " + k);
                } else {
                    if (plates.remove(k)) {
                        savePlates();
                        sender.sendMessage("§aپلیت حذف شد: " + k);
                    } else {
                        sender.sendMessage("§cاین پلیت ثبت نشده بود.");
                    }
                }
                return true;
            }
            default:
                sender.sendMessage("§e/checkpoint add | remove | list | clear");
                return true;
        }
    }

    @EventHandler
    public void onPlate(PlayerInteractEvent event) {
        if (event.getAction() != PlayerInteractEvent.Action.PHYSICAL) return;

        Block block = event.getBlock();
        if (!(block instanceof BlockPressurePlateBase)) return;

        Player player = event.getPlayer();
        Level level = player.getLevel();

        // فقط جهان پارکور
        if (parkourWorld.isEmpty() || !level.getName().equals(parkourWorld)) return;
        // فقط پلیت‌های ثبت‌شده
        if (!plates.contains(key(block))) return;

        Location old = checkpoints.get(player.getUniqueId());
        if (old != null
                && old.getLevel() == level
                && old.getFloorX() == block.getFloorX()
                && old.getFloorY() == block.getFloorY()
                && old.getFloorZ() == block.getFloorZ()) {
            return; // همین پلیت قبلاً سیو شده
        }

        Location cp = new Location(
                block.getFloorX() + 0.5,
                block.getFloorY() + 0.1,
                block.getFloorZ() + 0.5,
                player.getYaw(),
                player.getPitch(),
                level);
        checkpoints.put(player.getUniqueId(), cp);

        player.sendTitle(message, "", 5, 30, 10);
        level.addSound(player, Sound.RANDOM_LEVELUP);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Location cp = checkpoints.get(event.getPlayer().getUniqueId());
        // فقط وقتی چک‌پوینت داره و جهانش همون جهان پارکوره
        if (cp != null && cp.getLevel() != null && cp.getLevel().getName().equals(parkourWorld)) {
            event.setRespawnPosition(Pair.of(cp, SpawnPointType.PLAYER));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        checkpoints.remove(event.getPlayer().getUniqueId());
    }
}
