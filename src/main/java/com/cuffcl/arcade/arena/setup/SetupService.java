package com.cuffcl.arcade.arena.setup;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.arena.ValidationReport;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.util.Cuboid;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Guided arena setup. Staff never type coordinates: they stand in place or select corners with
 * the wand while the chat shows the current step, its progress and clickable actions.
 */
public final class SetupService {

    public static final String PERMISSION = "arcade.setup";
    /** Reach of {@code /minigame setup pos1|pos2} when aiming at a block. */
    public static final int CORNER_REACH = 6;
    private static final String OUTCOME = "setup.outcome.";

    private final ArcadeCore core;
    private final SetupWand wand;
    private final Map<UUID, SetupSession> sessions = new HashMap<>();
    private BukkitTask visualizer;

    public SetupService(ArcadeCore core) {
        this.core = core;
        this.wand = new SetupWand(core.plugin());
    }

    public SetupWand wand() {
        return wand;
    }

    public void start() {
        visualizer = Bukkit.getScheduler().runTaskTimer(core.plugin(), this::visualize, 10L, 10L);
    }

    public void stop() {
        if (visualizer != null) {
            visualizer.cancel();
            visualizer = null;
        }
        for (UUID id : sessions.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                wand.removeFrom(player);
            }
        }
        sessions.clear();
    }

    public Optional<SetupSession> session(Player player) {
        return Optional.ofNullable(sessions.get(player.getUniqueId()));
    }

    /** Ends the player's setup (cancel, quit, save) and takes the wand back. */
    public void end(Player player) {
        sessions.remove(player.getUniqueId());
        wand.removeFrom(player);
    }

    public static boolean validId(String id) {
        return id != null && id.matches("[a-z0-9_\\-]{2,32}");
    }

    /** Starts creating a new arena. */
    public boolean create(Player player, GameDefinition game, String arenaId) {
        Messages m = core.messages();
        String id = arenaId.toLowerCase(Locale.ROOT);
        if (!validId(id)) {
            player.sendMessage(m.prefixed("setup.invalid-id"));
            return false;
        }
        if (core.arenas().get(id).isPresent()) {
            player.sendMessage(m.prefixed("setup.id-exists", Messages.ph("arena", id)));
            return false;
        }
        ArenaDraft draft = new ArenaDraft(id, game.id());
        draft.worldName(player.getWorld().getName());
        begin(player, new SetupSession(player.getUniqueId(), game, draft, false));
        return true;
    }

    /** Edits an existing arena from its first step. */
    public boolean edit(Player player, Arena arena) {
        GameDefinition game = core.games().find(arena.gameId()).orElse(null);
        if (game == null) {
            player.sendMessage(core.messages().prefixed("setup.unknown-game", Messages.ph("game", arena.gameId())));
            return false;
        }
        if (core.arenas().isInUse(arena.id())) {
            player.sendMessage(core.messages().prefixed("setup.arena-busy", Messages.ph("arena", arena.id())));
            return false;
        }
        begin(player, new SetupSession(player.getUniqueId(), game, arena.toDraft(), true));
        return true;
    }

    private void begin(Player player, SetupSession session) {
        sessions.put(player.getUniqueId(), session);
        core.sounds().play(player, SoundIds.UI_CLICK);
        showStep(player, true);
    }

    /** {@code /minigame setup wand} and the menu button: hands the wand out again. */
    public void giveWand(Player player) {
        if (!sessions.containsKey(player.getUniqueId())) {
            player.sendMessage(core.messages().prefixed("setup.no-session"));
            return;
        }
        SetupWand.Placement placement = wand.place(player, core.messages());
        player.sendMessage(core.messages().prefixed(wandKey(placement), wandPlaceholders(placement)));
        if (placement.status() == SetupWand.Status.NO_ROOM) {
            player.sendMessage(core.messages().get("setup.wand.no-room-hint"));
        }
        core.sounds().play(player, placement.status() == SetupWand.Status.NO_ROOM ? SoundIds.UI_ERROR : SoundIds.UI_CLICK);
    }

    /** A wand was used with no setup open; it has just been taken away. */
    public void wandWithoutSetup(Player player) {
        player.sendMessage(core.messages().prefixed("setup.wand.removed-no-setup"));
    }

    private static String wandKey(SetupWand.Placement placement) {
        return switch (placement.status()) {
            case IN_HOTBAR -> "setup.wand.ready";
            case GIVEN -> "setup.wand.given";
            case MOVED_TO_HOTBAR -> "setup.wand.moved";
            case GIVEN_TO_INVENTORY -> "setup.wand.given-inventory";
            case IN_INVENTORY -> "setup.wand.in-inventory";
            case NO_ROOM -> "setup.wand.no-room";
        };
    }

    private static TagResolver[] wandPlaceholders(SetupWand.Placement placement) {
        int slot = placement.slot();
        boolean storage = slot >= SetupWand.HOTBAR && slot < SetupWand.STORAGE_END;
        return new TagResolver[] {
                Messages.ph("slot", slot < 0 ? "-" : String.valueOf(slot + 1)),
                Messages.ph("row", storage ? String.valueOf(slot / 9) : "-"),
                Messages.ph("column", storage ? String.valueOf(slot % 9 + 1) : "-")};
    }

    // ------------------------------------------------------------------ actions

    /** The player's setup; tells them when there is none (old chat buttons, after cancel or rejoin). */
    private Optional<SetupSession> active(Player player) {
        Optional<SetupSession> s = session(player);
        if (s.isEmpty()) {
            player.sendMessage(core.messages().prefixed("setup.no-session"));
        }
        return s;
    }

    public void primaryAction(Player player) {
        SetupSession s = active(player).orElse(null);
        if (s == null) {
            return;
        }
        SetupStep step = s.current();
        String result = step.kind() == ArenaFeature.Kind.REGIONS ? s.saveSelection()
                : step.kind() == ArenaFeature.Kind.NUMBER ? "use-value" : s.setPoint(player.getLocation());
        feedback(player, s, result);
    }

    public void addPoint(Player player) {
        active(player).ifPresent(s -> feedback(player, s, s.setPoint(player.getLocation())));
    }

    public void saveSelection(Player player) {
        active(player).ifPresent(s -> feedback(player, s, s.saveSelection()));
    }

    /** Sets the size category of the arena being set up. */
    public void setSize(Player player, ArenaSize size) {
        active(player).ifPresent(s -> {
            s.draft().profile(s.draft().profile().withSize(size));
            player.sendMessage(core.messages().prefixed("setup.size-set", Messages.ph("size", size.name()),
                    Messages.ph("capacity", capacityText(s.draft()))));
            core.sounds().play(player, SoundIds.SUCCESS);
        });
    }

    /** Sets the player range of the arena being set up; zeros go back to the range of its size. */
    public void setCapacity(Player player, int min, int max) {
        active(player).ifPresent(s -> {
            s.draft().profile(s.draft().profile().withCapacity(min, max));
            player.sendMessage(core.messages().prefixed("setup.size-set", Messages.ph("size", s.draft().profile().size().name()),
                    Messages.ph("capacity", capacityText(s.draft()))));
            core.sounds().play(player, SoundIds.SUCCESS);
        });
    }

    private String capacityText(ArenaDraft draft) {
        return draft.build().map(a -> {
            var c = core.arenas().capacityOf(a);
            return c.min() + "-" + c.max();
        }).orElse("set when the arena is complete");
    }

    public void setValue(Player player, double value) {
        active(player).ifPresent(s -> feedback(player, s, s.setNumber(value)));
    }

    public void undo(Player player) {
        active(player).ifPresent(s -> {
            s.undo();
            feedback(player, s, "undone");
        });
    }

    public void clear(Player player) {
        active(player).ifPresent(s -> {
            s.clearStep();
            feedback(player, s, "cleared");
        });
    }

    public void next(Player player) {
        active(player).ifPresent(s -> {
            if (!s.satisfied(s.current())) {
                player.sendMessage(core.messages().prefixed("setup.step-incomplete",
                        Messages.ph("min", s.current().min()), Messages.ph("count", s.count(s.current()))));
                core.sounds().play(player, SoundIds.UI_ERROR);
                return;
            }
            if (s.isLast()) {
                showChecklist(player, s);
            } else {
                s.next();
                showStep(player);
            }
        });
    }

    public void back(Player player) {
        active(player).ifPresent(s -> {
            s.back();
            showStep(player);
        });
    }

    /** Sets corner 1 ({@code first}) or corner 2 to a block, from the wand or the pos commands. */
    public void wandClick(Player player, Location block, boolean first) {
        SetupSession s = sessions.get(player.getUniqueId());
        Messages m = core.messages();
        if (s == null) {
            player.sendMessage(m.prefixed("setup.no-session"));
            return;
        }
        Location previous = first ? s.pos1() : s.pos2();
        Location corner = block.getBlock().getLocation();
        if (first) {
            s.pos1(corner);
        } else {
            s.pos2(corner);
        }
        int number = first ? 1 : 2;
        player.sendActionBar(m.get("setup.corner.actionbar", Messages.ph("corner", number), Messages.ph("pos", spaced(corner))));
        if (corner.equals(previous)) {
            // Held clicks repeat on the same block; it is confirmed in chat once.
            return;
        }
        player.sendMessage(m.prefixed("setup.corner.set", Messages.ph("corner", number), Messages.ph("pos", spaced(corner))));
        player.sendMessage(selectionLine(s));
        markCorner(player, corner, first);
        core.sounds().play(player, SoundIds.UI_CLICK);
    }

    /** {@code /minigame setup pos1|pos2}: the block the player looks at, else the block they stand on. */
    public void cornerHere(Player player, boolean first) {
        if (!sessions.containsKey(player.getUniqueId())) {
            player.sendMessage(core.messages().prefixed("setup.no-session"));
            return;
        }
        Block target = player.getTargetBlockExact(CORNER_REACH);
        if (target == null || target.getType().isAir()) {
            Block feet = player.getLocation().getBlock();
            Block below = feet.getRelative(BlockFace.DOWN);
            target = below.getType().isAir() ? feet : below;
        }
        wandClick(player, target.getLocation(), first);
    }

    /** {@code /minigame setup selection}: both corners and the size. */
    public void showSelection(Player player) {
        SetupSession s = sessions.get(player.getUniqueId());
        if (s == null) {
            player.sendMessage(core.messages().prefixed("setup.no-session"));
            return;
        }
        player.sendMessage(selectionLine(s));
    }

    private Component selectionLine(SetupSession s) {
        Messages m = core.messages();
        Location a = s.pos1();
        Location b = s.pos2();
        if (a != null && b != null && !a.getWorld().equals(b.getWorld())) {
            return m.prefixed("setup.selection.different-worlds", Messages.ph("from", tuple(a)), Messages.ph("to", tuple(b)),
                    Messages.ph("world1", a.getWorld().getName()), Messages.ph("world2", b.getWorld().getName()));
        }
        Cuboid sel = s.selection();
        Component line = m.prefixed(sel == null ? "setup.selection.partial" : "setup.selection.complete",
                Messages.ph("from", tuple(a)), Messages.ph("to", tuple(b)),
                Messages.ph("size", sel == null ? "-" : size(sel)));
        if (sel != null && s.current().kind() == ArenaFeature.Kind.REGIONS) {
            line = line.append(Component.space()).append(button("setup.button-region", "/minigame setup region"));
        }
        return line;
    }

    private static String spaced(Location l) {
        return l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ();
    }

    private String tuple(Location l) {
        return l == null ? core.messages().raw("setup.selection.unset")
                : "(" + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ() + ")";
    }

    private static String size(Cuboid c) {
        return c.sizeX() + "x" + c.sizeY() + "x" + c.sizeZ();
    }

    /** A short burst on the selected block, shown to the admin only. */
    private static void markCorner(Player player, Location corner, boolean first) {
        Particle.DustOptions dust = new Particle.DustOptions(first ? Color.fromRGB(255, 150, 30) : Color.fromRGB(60, 200, 255), 1.4f);
        player.spawnParticle(Particle.DUST, corner.getX() + 0.5, corner.getY() + 0.5, corner.getZ() + 0.5, 14, 0.32, 0.32, 0.32, 0, dust);
    }

    /**
     * Reports an action's result. Success lines name what was recorded and are printed only for
     * "set" and "added", which the session returns only after the value was stored.
     */
    private void feedback(Player player, SetupSession s, String result) {
        Messages m = core.messages();
        SetupStep step = s.current();
        boolean ok = result.equals("set") || result.equals("added") || result.equals("undone") || result.equals("cleared");
        Cuboid sel = s.selection();
        String key = switch (result) {
            case "set" -> step.base() == SetupStep.Base.BOUNDS ? "setup.saved.region"
                    : step.kind() == ArenaFeature.Kind.NUMBER ? "setup.saved.value" : "setup.saved.point";
            case "added" -> step.kind() == ArenaFeature.Kind.REGIONS ? "setup.saved.region-added" : "setup.saved.point-added";
            default -> OUTCOME + result;
        };
        player.sendMessage(m.prefixed(key, Messages.ph("count", s.count(step)),
                Messages.ph("max", step.max()), Messages.ph("min", step.min()), Messages.ph("title", step.title()),
                Messages.ph("value", recordedValue(s, step, player)),
                Messages.ph("size", sel == null ? "-" : size(sel)),
                Messages.ph("world", s.draft().worldName() == null ? "-" : s.draft().worldName())));
        core.sounds().play(player, ok ? SoundIds.SUCCESS : SoundIds.UI_ERROR);
        if (result.equals("set") && step.kind() != ArenaFeature.Kind.POINTS && !s.isLast()) {
            s.next();
        }
        showStep(player);
    }

    /** What a successful action just stored, for the confirmation line. */
    private String recordedValue(SetupSession s, SetupStep step, Player player) {
        ArenaDraft d = s.draft();
        if (step.base() == SetupStep.Base.BOUNDS) {
            return d.bounds() == null ? "-" : size(d.bounds());
        }
        if (step.kind() == ArenaFeature.Kind.REGIONS) {
            List<Cuboid> regions = d.allRegions().getOrDefault(step.key(), List.of());
            return regions.isEmpty() ? "-" : size(regions.get(regions.size() - 1));
        }
        if (step.kind() == ArenaFeature.Kind.NUMBER) {
            Double value = d.options().get(step.key());
            return value == null ? "-" : String.valueOf(value);
        }
        return spaced(player.getLocation());
    }

    // ------------------------------------------------------------------ chat UI

    public void showStep(Player player) {
        showStep(player, false);
    }

    /**
     * Prints the current step. Region steps (and the first step, {@code giveWand}) make sure the
     * player holds the wand and say where it is, or that it could not be given.
     */
    private void showStep(Player player, boolean giveWand) {
        SetupSession s = sessions.get(player.getUniqueId());
        if (s == null) {
            return;
        }
        Messages m = core.messages();
        SetupStep step = s.current();
        boolean regionStep = step.kind() == ArenaFeature.Kind.REGIONS;
        SetupWand.Placement placement = giveWand || regionStep ? wand.place(player, m) : null;
        String gameName = core.messages().has("games." + s.game().id() + ".name")
                ? PlainTextComponentSerializer.plainText()
                .serialize(m.get("games." + s.game().id() + ".name")) : s.game().displayName();
        player.sendMessage(m.get("setup.divider"));
        player.sendMessage(m.get("setup.header", Messages.ph("game", gameName.toUpperCase(Locale.ROOT)),
                Messages.ph("arena", s.draft().id())));
        player.sendMessage(m.get("setup.step", Messages.ph("index", s.index() + 1), Messages.ph("total", s.steps().size()),
                Messages.ph("title", step.title()),
                Messages.ph("optional", step.optional() ? " (optional)" : "")));
        player.sendMessage(m.get("setup.instruction", Messages.ph("text", step.instruction())));
        player.sendMessage(m.get("setup.progress", Messages.ph("count", s.count(step)),
                Messages.ph("required", step.kind() == ArenaFeature.Kind.NUMBER ? "-" : String.valueOf(step.min())),
                Messages.ph("max", step.kind() == ArenaFeature.Kind.NUMBER ? "-" : String.valueOf(step.max())),
                Messages.ph("value", describeValue(s, step))));
        if (regionStep) {
            player.sendMessage(m.get("setup.corners", Messages.ph("from", tuple(s.pos1())), Messages.ph("to", tuple(s.pos2()))));
        }
        if (placement != null && (regionStep || placement.status() != SetupWand.Status.IN_HOTBAR)) {
            player.sendMessage(m.get(wandKey(placement), wandPlaceholders(placement)));
            if (placement.status() == SetupWand.Status.NO_ROOM) {
                player.sendMessage(m.get("setup.wand.no-room-hint"));
                core.sounds().play(player, SoundIds.UI_ERROR);
            }
        }
        Component buttons = Component.empty();
        switch (step.kind()) {
            case POINT -> buttons = buttons.append(button("setup.button-set", "/minigame setup set"));
            case POINTS -> buttons = buttons.append(button("setup.button-add", "/minigame setup add"));
            case REGIONS -> buttons = buttons.append(button("setup.button-region", "/minigame setup region"))
                    .append(Component.space()).append(button("setup.button-wand", "/minigame setup wand"));
            case NUMBER -> buttons = buttons.append(m.get("setup.button-value")
                    .clickEvent(ClickEvent.suggestCommand("/minigame setup value "))
                    .hoverEvent(HoverEvent.showText(m.get("setup.button-value-hover",
                            Messages.ph("min", step.min()), Messages.ph("max", step.max())))));
            default -> throw new IllegalStateException();
        }
        buttons = buttons.append(Component.space()).append(button("setup.button-undo", "/minigame setup undo"))
                .append(Component.space()).append(button("setup.button-back", "/minigame setup back"))
                .append(Component.space()).append(button(s.isLast() ? "setup.button-finish" : "setup.button-next",
                        "/minigame setup next"))
                .append(Component.space()).append(button("setup.button-cancel", "/minigame setup cancel"));
        player.sendMessage(buttons);
        player.sendMessage(m.get("setup.divider"));
    }

    private Component button(String key, String command) {
        return core.messages().get(key).clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(command)));
    }

    private String describeValue(SetupSession s, SetupStep step) {
        ArenaDraft d = s.draft();
        return switch (step.base()) {
            case CENTER -> d.center() == null ? "-" : d.center().describe();
            case SPECTATOR -> d.spectator() == null ? "-" : d.spectator().describe();
            case BOUNDS -> d.bounds() == null ? "-" : size(d.bounds());
            case NONE -> step.kind() == ArenaFeature.Kind.NUMBER
                    ? String.valueOf(d.options().getOrDefault(step.key(), Double.NaN)).replace("NaN", "default")
                    : String.valueOf(s.count(step));
        };
    }

    public ValidationReport validate(ArenaDraft draft) {
        return core.arenas().validate(draft);
    }

    /** Prints a validation checklist with the save buttons. */
    public void showChecklist(Player player, SetupSession s) {
        ValidationReport report = validate(s.draft());
        printReport(player, report);
        Messages m = core.messages();
        player.sendMessage(m.get("setup.size-line", Messages.ph("size", s.draft().profile().size().name()),
                Messages.ph("capacity", capacityText(s.draft()))));
        player.sendMessage(button("setup.button-small", "/minigame setup size small").append(Component.space())
                .append(button("setup.button-medium", "/minigame setup size medium")).append(Component.space())
                .append(button("setup.button-large", "/minigame setup size large")).append(Component.space())
                .append(m.get("setup.button-capacity").clickEvent(ClickEvent.suggestCommand("/minigame setup capacity "))
                        .hoverEvent(HoverEvent.showText(Component.text("/minigame setup capacity <min> <max>")))));
        Component buttons = report.isValid()
                ? button("setup.button-save-enable", "/minigame setup save")
                : m.get("setup.cannot-enable");
        buttons = buttons.append(Component.space()).append(button("setup.button-save-disabled", "/minigame setup save disabled"))
                .append(Component.space()).append(button("setup.button-back", "/minigame setup back"));
        player.sendMessage(buttons);
    }

    public void printReport(CommandSender player, ValidationReport report) {
        Messages m = core.messages();
        player.sendMessage(m.get("setup.report-header", Messages.ph("arena", report.arenaId())));
        for (ValidationReport.Check check : report.checks()) {
            String key = switch (check.status()) {
                case OK -> "setup.check-ok";
                case WARNING -> "setup.check-warn";
                case FAILED -> "setup.check-fail";
            };
            player.sendMessage(m.get(key, Messages.ph("label", check.label()), Messages.ph("detail", check.detail())));
        }
        player.sendMessage(m.get(report.isValid() ? "setup.report-valid" : "setup.report-invalid"));
    }

    /** Saves the draft; enables it only when valid and requested. */
    public void save(Player player, boolean enable) {
        SetupSession s = sessions.get(player.getUniqueId());
        Messages m = core.messages();
        if (s == null) {
            player.sendMessage(m.prefixed("setup.no-session"));
            return;
        }
        ValidationReport report = validate(s.draft());
        boolean valid = report.isValid();
        s.draft().enabled(enable && valid);
        Optional<Arena> arena = s.draft().build();
        if (arena.isEmpty()) {
            player.sendMessage(m.prefixed("setup.missing-base"));
            printReport(player, report);
            return;
        }
        core.arenas().put(arena.get());
        core.arenas().save().whenCompleteAsync((ok, ex) -> {
            if (ex != null) {
                player.sendMessage(m.prefixed("setup.save-failed"));
                core.logger().severe("Saving arenas.yml failed: " + ex.getMessage());
            } else {
                player.sendMessage(m.prefixed(arena.get().enabled() ? "setup.saved-enabled" : "setup.saved-disabled",
                        Messages.ph("arena", arena.get().id())));
                core.sounds().play(player, SoundIds.SUCCESS);
            }
        }, core.mainThread());
        if (enable && !valid) {
            printReport(player, report);
        }
        end(player);
    }

    // ------------------------------------------------------------------ visualisation

    private void visualize() {
        for (Map.Entry<UUID, SetupSession> e : sessions.entrySet()) {
            Player player = Bukkit.getPlayer(e.getKey());
            if (player == null) {
                continue;
            }
            SetupSession s = e.getValue();
            Cuboid selection = s.selection();
            World world = player.getWorld();
            if (selection != null && s.pos1().getWorld().equals(world)) {
                outline(player, world, selection, Color.fromRGB(255, 200, 40));
            }
            cornerMarker(player, s.pos1(), Color.fromRGB(255, 150, 30));
            cornerMarker(player, s.pos2(), Color.fromRGB(60, 200, 255));
            ArenaDraft d = s.draft();
            if (d.worldName() == null || !d.worldName().equals(world.getName())) {
                continue;
            }
            if (d.bounds() != null) {
                outline(player, world, d.bounds(), Color.fromRGB(80, 200, 255));
            }
            SetupStep step = s.current();
            if (step.base() == SetupStep.Base.NONE) {
                for (ArenaPoint p : d.allPoints().getOrDefault(step.key(), List.of())) {
                    player.spawnParticle(Particle.HAPPY_VILLAGER, p.x(), p.y() + 0.3, p.z(), 4, 0.15, 0.3, 0.15, 0);
                }
                for (Cuboid c : d.allRegions().getOrDefault(step.key(), List.of())) {
                    outline(player, world, c, Color.fromRGB(120, 255, 120));
                }
            }
            if (d.center() != null) {
                player.spawnParticle(Particle.END_ROD, d.center().x(), d.center().y() + 0.5, d.center().z(), 2, 0.05, 0.3, 0.05, 0);
            }
        }
    }

    /** A few particles on top of a selected corner block, so it can be found again. */
    private static void cornerMarker(Player player, Location corner, Color color) {
        if (corner == null || !corner.getWorld().equals(player.getWorld())
                || corner.distanceSquared(player.getLocation()) > 64 * 64) {
            return;
        }
        player.spawnParticle(Particle.DUST, corner.getX() + 0.5, corner.getY() + 1.05, corner.getZ() + 0.5, 3, 0.25, 0.02, 0.25, 0,
                new Particle.DustOptions(color, 1.0f));
    }

    private static void outline(Player player, World world, Cuboid c, Color color) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);
        double x1 = c.minX();
        double y1 = c.minY();
        double z1 = c.minZ();
        double x2 = c.maxX() + 1;
        double y2 = c.maxY() + 1;
        double z2 = c.maxZ() + 1;
        Location eye = player.getLocation();
        double[][] edges = {
                {x1, y1, z1, x2, y1, z1}, {x1, y1, z2, x2, y1, z2}, {x1, y2, z1, x2, y2, z1}, {x1, y2, z2, x2, y2, z2},
                {x1, y1, z1, x1, y1, z2}, {x2, y1, z1, x2, y1, z2}, {x1, y2, z1, x1, y2, z2}, {x2, y2, z1, x2, y2, z2},
                {x1, y1, z1, x1, y2, z1}, {x2, y1, z1, x2, y2, z1}, {x1, y1, z2, x1, y2, z2}, {x2, y1, z2, x2, y2, z2}};
        for (double[] e : edges) {
            double length = Math.sqrt(Math.pow(e[3] - e[0], 2) + Math.pow(e[4] - e[1], 2) + Math.pow(e[5] - e[2], 2));
            int steps = (int) Math.min(48, Math.max(2, length));
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps;
                double x = e[0] + (e[3] - e[0]) * t;
                double y = e[1] + (e[4] - e[1]) * t;
                double z = e[2] + (e[5] - e[2]) * t;
                double dx = eye.getX() - x;
                double dy = eye.getY() - y;
                double dz = eye.getZ() - z;
                if (dx * dx + dy * dy + dz * dz < 64 * 64) {
                    player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
                }
            }
        }
    }
}
