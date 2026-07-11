package com.deadlyhunter.modkit.client;

import com.deadlyhunter.modkit.Modkit;
import com.deadlyhunter.modkit.content.armor.ArmorSetDefinition;
import com.deadlyhunter.modkit.content.block.BlockDefinition;
import com.deadlyhunter.modkit.content.item.ItemDefinition;
import com.deadlyhunter.modkit.content.ore.OreDefinition;
import com.deadlyhunter.modkit.content.recipe.RecipeDefinition;
import com.deadlyhunter.modkit.content.recipe.RecipeOverrideDefinition;
import com.deadlyhunter.modkit.content.tool.ToolDefinition;
import com.deadlyhunter.modkit.content.weapon.WeaponDefinition;
import com.deadlyhunter.modkit.core.AuthorConfig;
import com.deadlyhunter.modkit.core.ProjectInfo;
import com.deadlyhunter.modkit.core.WorkspaceManager;
import com.deadlyhunter.modkit.export.ProjectExporter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.io.IOException;
import java.util.Comparator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

public final class ClientProjectActions {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final int MAX_PNG_BYTES = 1024 * 1024;
    private static final java.util.Set<String> VALID_FACES =
            java.util.Set.of("", "front", "top", "bottom", "north", "south", "east", "west", "up", "down");

    private ClientProjectActions() {}

    private static void ok(String text) {
        message("\u00a7a[Modkit] " + text, null);
    }

    private static void fail(String text) {
        message("\u00a7c[Modkit] " + text, null);
    }

    private static void message(String text, MutableComponent extra) {
        Minecraft mc = Minecraft.getInstance();
        Component base = Component.literal(text);
        Component line = extra == null ? base : Component.literal(text).append(extra);
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.displayClientMessage(line, false);
            } else {
                Modkit.LOGGER.info("[Modkit] {}", text);
            }
        });
    }

    private static MutableComponent copyablePath(Path path) {
        String pathStr = path.toAbsolutePath().toString();
        return Component.literal(pathStr).withStyle(Style.EMPTY
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, pathStr))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal("Click to copy path"))));
    }

    public static void saveItem(String modName, String itemId, String json) {
        String err = saveItemInternal(modName, itemId, json);
        if (err != null) fail("Save failed: " + err); else ok("Saved item '" + itemId + "'.");
    }

    private static String saveItemInternal(String modName, String itemId, String json) {
        if (!WorkspaceManager.exists(modName)) return "Workspace '" + modName + "' does not exist.";
        ItemDefinition def;
        try { def = GSON.fromJson(json, ItemDefinition.class); }
        catch (Exception e) { return "Invalid JSON: " + e.getMessage(); }
        if (def == null) return "Item definition is empty.";
        if (!itemId.equals(def.id)) return "Item id mismatch: " + itemId + " vs " + def.id;
        String v = def.validate();
        if (v != null) return v;
        return writeJson(modName, "items", def.id, GSON.toJson(def));
    }

    public static void deleteItem(String modName, String itemId) {
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        if (!itemId.matches("[a-z0-9_]{1,40}")) { fail("Delete failed: Invalid item id."); return; }
        Path ws = WorkspaceManager.getWorkspacePath(modName);
        Path json = ws.resolve("modkit").resolve("items").resolve(itemId + ".json");
        Path png = ws.resolve("assets").resolve("textures").resolve("item").resolve(itemId + ".png");
        if (!Files.exists(json)) { fail("Delete failed: Item '" + itemId + "' not found."); return; }
        try {
            Files.delete(json);
            deleteQuietly(png);
            ok("Deleted item '" + itemId + "'.");
        } catch (IOException e) { fail("Delete failed: I/O error: " + e.getMessage()); }
    }

    public static void setItemTexture(String modName, String itemId, byte[] pngData) {
        if (!WorkspaceManager.exists(modName)) { fail("Texture upload failed: Workspace does not exist."); return; }
        if (!itemId.matches("[a-z0-9_]{1,40}")) { fail("Texture upload failed: Invalid item id."); return; }
        String magic = checkPng(pngData);
        if (magic != null) { fail("Texture upload failed: " + magic); return; }
        Path target = WorkspaceManager.getWorkspacePath(modName)
                .resolve("assets").resolve("textures").resolve("item").resolve(itemId + ".png");
        String err = writeBytes(target, pngData);
        if (err != null) fail("Texture upload failed: " + err); else ok("Texture set for '" + itemId + "'.");
    }

    public static void saveBlock(String modName, String blockId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace '" + modName + "' does not exist."); return; }
        BlockDefinition def;
        try { def = GSON.fromJson(json, BlockDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Block definition is empty."); return; }
        if (!blockId.equals(def.id)) { fail("Save failed: Block id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "blocks", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved block '" + blockId + "'.");
    }

    public static void deleteBlock(String modName, String blockId) {
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        if (!blockId.matches("[a-z0-9_]{1,40}")) { fail("Delete failed: Invalid block id."); return; }
        Path ws = WorkspaceManager.getWorkspacePath(modName);
        Path json = ws.resolve("modkit").resolve("blocks").resolve(blockId + ".json");
        if (!Files.exists(json)) { fail("Delete failed: Block '" + blockId + "' not found."); return; }
        try {
            Files.delete(json);
            Path texDir = ws.resolve("assets").resolve("textures").resolve("block");
            deleteQuietly(texDir.resolve(blockId + ".png"));
            for (String suffix : new String[]{"front", "top", "bottom", "north", "south", "east", "west", "up", "down"}) {
                deleteQuietly(texDir.resolve(blockId + "_" + suffix + ".png"));
            }
            ok("Deleted block '" + blockId + "'.");
        } catch (IOException e) { fail("Delete failed: I/O error: " + e.getMessage()); }
    }

    public static void setBlockTexture(String modName, String blockId, String face, byte[] pngData) {
        if (face == null) face = "";
        if (!WorkspaceManager.exists(modName)) { fail("Texture upload failed: Workspace does not exist."); return; }
        if (!blockId.matches("[a-z0-9_]{1,40}")) { fail("Texture upload failed: Invalid block id."); return; }
        if (!VALID_FACES.contains(face)) { fail("Texture upload failed: Invalid face suffix."); return; }
        String magic = checkPng(pngData);
        if (magic != null) { fail("Texture upload failed: " + magic); return; }
        String fileName = face.isEmpty() ? blockId + ".png" : blockId + "_" + face + ".png";
        Path target = WorkspaceManager.getWorkspacePath(modName)
                .resolve("assets").resolve("textures").resolve("block").resolve(fileName);
        String err = writeBytes(target, pngData);
        String faceInfo = face.isEmpty() ? "" : " (" + face + ")";
        if (err != null) fail("Texture upload failed: " + err);
        else ok("Texture set for block '" + blockId + "'" + faceInfo + ".");
    }

    public static void saveOre(String modName, String oreId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace not found."); return; }
        OreDefinition def;
        try { def = GSON.fromJson(json, OreDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Ore definition is empty."); return; }
        if (!oreId.equals(def.id)) { fail("Save failed: Ore id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "ores", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved ore '" + oreId + "'.");
    }

    public static void deleteOre(String modName, String oreId) {
        deleteSimple(modName, "ores", oreId, "[a-z0-9_]{1,40}", "ore");
    }

    public static void saveRecipe(String modName, String recipeId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace not found."); return; }
        RecipeDefinition def;
        try { def = GSON.fromJson(json, RecipeDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Recipe definition is empty."); return; }
        if (!recipeId.equals(def.id)) { fail("Save failed: Recipe id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "recipes", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved recipe '" + recipeId + "'.");
    }

    public static void deleteRecipe(String modName, String recipeId) {
        deleteSimple(modName, "recipes", recipeId, "[a-z0-9_]{1,40}", "recipe");
    }

    public static void saveOverride(String modName, String overrideId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace not found."); return; }
        RecipeOverrideDefinition def;
        try { def = GSON.fromJson(json, RecipeOverrideDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Override definition is empty."); return; }
        if (!overrideId.equals(def.id)) { fail("Save failed: Override id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "overrides", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved override '" + overrideId + "'.");
    }

    public static void deleteOverride(String modName, String overrideId) {
        deleteSimple(modName, "overrides", overrideId, "[a-z0-9_]{1,48}", "override");
    }

    public static void saveWeapon(String modName, String weaponId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace not found."); return; }
        WeaponDefinition def;
        try { def = GSON.fromJson(json, WeaponDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Weapon definition is empty."); return; }
        if (!weaponId.equals(def.id)) { fail("Save failed: Weapon id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "weapons", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved weapon '" + weaponId + "'.");
    }

    public static void deleteWeapon(String modName, String weaponId) {
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        if (!weaponId.matches("[a-z0-9_]{1,40}")) { fail("Delete failed: Invalid weapon id."); return; }
        Path ws = WorkspaceManager.getWorkspacePath(modName);
        Path json = ws.resolve("modkit").resolve("weapons").resolve(weaponId + ".json");
        Path tex = ws.resolve("assets").resolve("textures").resolve("item").resolve(weaponId + ".png");
        if (!Files.exists(json)) { fail("Delete failed: Weapon not found."); return; }
        try { Files.delete(json); deleteQuietly(tex); ok("Deleted weapon '" + weaponId + "'."); }
        catch (IOException e) { fail("Delete failed: I/O error: " + e.getMessage()); }
    }

    public static void saveTool(String modName, String toolId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace not found."); return; }
        ToolDefinition def;
        try { def = GSON.fromJson(json, ToolDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Tool definition is empty."); return; }
        if (!toolId.equals(def.id)) { fail("Save failed: Tool id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "tools", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved tool '" + toolId + "'.");
    }

    public static void deleteTool(String modName, String toolId) {
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        if (!toolId.matches("[a-z0-9_]{1,40}")) { fail("Delete failed: Invalid tool id."); return; }
        Path ws = WorkspaceManager.getWorkspacePath(modName);
        Path json = ws.resolve("modkit").resolve("tools").resolve(toolId + ".json");
        Path tex = ws.resolve("assets").resolve("textures").resolve("item").resolve(toolId + ".png");
        if (!Files.exists(json)) { fail("Delete failed: Tool not found."); return; }
        try { Files.delete(json); deleteQuietly(tex); ok("Deleted tool '" + toolId + "'."); }
        catch (IOException e) { fail("Delete failed: I/O error: " + e.getMessage()); }
    }

    public static void saveArmor(String modName, String setId, String json) {
        if (!WorkspaceManager.exists(modName)) { fail("Save failed: Workspace not found."); return; }
        ArmorSetDefinition def;
        try { def = GSON.fromJson(json, ArmorSetDefinition.class); }
        catch (Exception e) { fail("Save failed: Invalid JSON: " + e.getMessage()); return; }
        if (def == null) { fail("Save failed: Armor set definition is empty."); return; }
        if (!setId.equals(def.id)) { fail("Save failed: Armor set id mismatch."); return; }
        String v = def.validate();
        if (v != null) { fail("Save failed: " + v); return; }
        String err = writeJson(modName, "armor", def.id, GSON.toJson(def));
        if (err != null) fail("Save failed: " + err); else ok("Saved armor set '" + setId + "'.");
    }

    public static void deleteArmor(String modName, String setId) {
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        if (!setId.matches("[a-z0-9_]{1,32}")) { fail("Delete failed: Invalid armor set id."); return; }
        Path ws = WorkspaceManager.getWorkspacePath(modName);
        Path json = ws.resolve("modkit").resolve("armor").resolve(setId + ".json");
        if (!Files.exists(json)) { fail("Delete failed: Armor set not found."); return; }
        try {
            Files.delete(json);
            Path itemTexDir = ws.resolve("assets").resolve("textures").resolve("item");
            for (String pieceType : ArmorSetDefinition.PIECE_TYPES) {
                deleteQuietly(itemTexDir.resolve(setId + "_" + pieceType + ".png"));
            }
            Path armorTexDir = ws.resolve("assets").resolve("textures").resolve("armor");
            deleteQuietly(armorTexDir.resolve(setId + "_layer_1.png"));
            deleteQuietly(armorTexDir.resolve(setId + "_layer_2.png"));
            ok("Deleted armor set '" + setId + "'.");
        } catch (IOException e) { fail("Delete failed: I/O error: " + e.getMessage()); }
    }

    public static void setArmorTexture(String modName, String fileName, String kind, byte[] png) {
        if (!WorkspaceManager.exists(modName)) { fail("Texture failed: Workspace not found."); return; }
        if (fileName == null || !fileName.matches("[a-z0-9_]{1,72}")) { fail("Texture failed: Invalid texture file name."); return; }
        if (!"icon".equals(kind) && !"layer".equals(kind)) { fail("Texture failed: Invalid texture kind."); return; }
        if (png == null || png.length == 0) { fail("Texture failed: Empty file."); return; }
        if (png.length > MAX_PNG_BYTES) { fail("Texture failed: PNG too large (max 1MB)."); return; }
        if (png.length < 8 || (png[0] & 0xFF) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') {
            fail("Texture failed: File is not a valid PNG."); return;
        }
        String subDir = "icon".equals(kind) ? "item" : "armor";
        Path target = WorkspaceManager.getWorkspacePath(modName)
                .resolve("assets").resolve("textures").resolve(subDir).resolve(fileName + ".png");
        String err = writeBytes(target, png);
        if (err != null) fail("Texture failed: " + err); else ok("Texture saved: " + fileName + ".png");
    }

    public static void createWorkspace(String modName) {
        if (!AuthorConfig.isSet()) { fail("Set an author prefix first."); return; }
        WorkspaceManager.CreateResult result = WorkspaceManager.create(AuthorConfig.getAuthor(), modName);
        if (result.success) ok("Created workspace '" + modName + "'.");
        else fail(result.message);
    }

    public static void deleteWorkspace(String modName) {
        if (!modName.matches("[a-z0-9_]{1,30}")) { fail("Delete failed: Invalid workspace name."); return; }
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        Path workspace = WorkspaceManager.getWorkspacePath(modName);
        try (Stream<Path> walk = Files.walk(workspace)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) {}
            });
            Modkit.LOGGER.info("[Modkit] Deleted workspace: {}", workspace);
            ok("Deleted workspace '" + modName + "'.");
        } catch (IOException e) {
            Modkit.LOGGER.error("[Modkit] Failed to delete " + workspace, e);
            fail("Delete failed: I/O error: " + e.getMessage());
        }
    }

    public static void setAuthor(String prefix) {
        if (!AuthorConfig.isValid(prefix)) { fail(AuthorConfig.getValidationHint()); return; }
        AuthorConfig.setAuthor(prefix);
        ok("Author set to '" + prefix + "'.");
    }

    public static void updateProjectInfo(String modName, String displayName, String description,
                                         String version, String license) {
        ProjectInfo info = WorkspaceManager.loadProject(modName);
        if (info == null) { fail("Workspace not found."); return; }
        if (license != null && !license.isBlank()) {
            if (!Arrays.asList(ProjectInfo.LICENSE_OPTIONS).contains(license)) {
                fail("Unknown license: " + license); return;
            }
            info.license = license;
        }
        if (displayName != null && !displayName.isBlank()) info.displayName = displayName;
        if (description != null) info.description = description;
        if (version != null && !version.isBlank()) info.version = version;

        Path target = WorkspaceManager.getWorkspacePath(modName).resolve("project_info.json");
        try {
            Files.writeString(target, GSON.toJson(info));
            Modkit.LOGGER.info("[Modkit] Updated project info: {}", target);
            ok("Project info updated.");
        } catch (IOException e) {
            Modkit.LOGGER.error("[Modkit] Failed to write " + target, e);
            fail("I/O error: " + e.getMessage());
        }
    }

    public static void exportProject(String modName) {
        ok("Exporting '" + modName + "'...");
        ProjectExporter.ExportResult result = ProjectExporter.export(modName);
        if (!result.success) { fail(result.message); return; }
        ok("Exported '" + modName + ".jar' ("
                + result.itemCount + " items, " + result.blockCount + " blocks, "
                + result.oreCount + " ores, " + result.recipeCount + " recipes, "
                + result.weaponCount + " weapons, " + result.toolCount + " tools, "
                + result.armorSetCount + " armor sets)");
        message("\u00a77File: \u00a7r", copyablePath(result.jarPath));
        message("\u00a77Folder: \u00a7r", copyablePath(result.jarPath.getParent()));
        if (!result.warnings.isEmpty()) {
            fail(result.warnings.size() + " warning(s):");
            for (String w : result.warnings) message("\u00a77  - " + w, null);
        }
        message("\u00a77Drop the .jar into your \u00a7fmods\u00a77 folder to use the mod.", null);
    }

    private static String writeJson(String modName, String category, String id, String pretty) {
        Path target = WorkspaceManager.getWorkspacePath(modName)
                .resolve("modkit").resolve(category).resolve(id + ".json");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, pretty);
            Modkit.LOGGER.info("[Modkit] Saved {} file: {}", category, target);
            return null;
        } catch (IOException e) {
            Modkit.LOGGER.error("[Modkit] Failed to write " + target, e);
            return "I/O error: " + e.getMessage();
        }
    }

    private static String writeBytes(Path target, byte[] data) {
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, data);
            Modkit.LOGGER.info("[Modkit] Saved binary file: {}", target);
            return null;
        } catch (IOException e) {
            Modkit.LOGGER.error("[Modkit] Failed to write " + target, e);
            return "I/O error: " + e.getMessage();
        }
    }

    private static void deleteSimple(String modName, String category, String id, String idPattern, String label) {
        if (!WorkspaceManager.exists(modName)) { fail("Delete failed: Workspace not found."); return; }
        if (!id.matches(idPattern)) { fail("Delete failed: Invalid " + label + " id."); return; }
        Path json = WorkspaceManager.getWorkspacePath(modName)
                .resolve("modkit").resolve(category).resolve(id + ".json");
        if (!Files.exists(json)) { fail("Delete failed: " + label + " not found."); return; }
        try { Files.delete(json); ok("Deleted " + label + " '" + id + "'."); }
        catch (IOException e) { fail("Delete failed: I/O error: " + e.getMessage()); }
    }

    private static String checkPng(byte[] data) {
        if (data == null || data.length < PNG_MAGIC.length) return "Not a valid PNG (too short).";
        for (int i = 0; i < PNG_MAGIC.length; i++) {
            if (data[i] != PNG_MAGIC[i]) return "Not a valid PNG (wrong magic bytes).";
        }
        return null;
    }

    private static void deleteQuietly(Path p) {
        try { if (Files.exists(p)) Files.delete(p); } catch (IOException ignored) {}
    }
}
