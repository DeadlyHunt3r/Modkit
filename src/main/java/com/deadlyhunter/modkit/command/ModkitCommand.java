package com.deadlyhunter.modkit.command;

import com.deadlyhunter.modkit.client.ClientHandler;
import com.deadlyhunter.modkit.client.ClientProjectActions;
import com.deadlyhunter.modkit.core.AuthorConfig;
import com.deadlyhunter.modkit.core.ProjectInfo;
import com.deadlyhunter.modkit.core.WorkspaceManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class ModkitCommand {

    private ModkitCommand() {}

    private static final SuggestionProvider<CommandSourceStack> WORKSPACE_SUGGESTIONS =
            (ctx, builder) -> suggestWorkspaces(builder);

    private static CompletableFuture<Suggestions> suggestWorkspaces(SuggestionsBuilder builder) {
        for (String name : WorkspaceManager.listWorkspaces()) {
            if (name.toLowerCase().startsWith(builder.getRemainingLowerCase())) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("modkit")
                        .executes(ModkitCommand::openGui)
                        .then(Commands.literal("help")
                                .executes(ModkitCommand::help))
                        .then(Commands.literal("setauthor")
                                .then(Commands.argument("prefix", StringArgumentType.word())
                                        .executes(ModkitCommand::setAuthor)))
                        .then(Commands.literal("create")
                                .then(Commands.argument("modname", StringArgumentType.word())
                                        .executes(ModkitCommand::create)))
                        .then(Commands.literal("list")
                                .executes(ModkitCommand::list))
                        .then(Commands.literal("export")
                                .then(Commands.argument("modname", StringArgumentType.word())
                                        .suggests(WORKSPACE_SUGGESTIONS)
                                        .executes(ModkitCommand::export)))
        );
    }

    private static int openGui(CommandContext<CommandSourceStack> ctx) {
        ClientHandler.openMainScreen();
        return 1;
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        send(source, "\u00a7e=== Modkit Shortcuts ===");
        send(source, "\u00a77/modkit\u00a7r - Open the visual editor");
        send(source, "\u00a77/modkit setauthor <prefix>\u00a7r - Quick set author");
        send(source, "\u00a77/modkit create <modname>\u00a7r - Quick create workspace");
        send(source, "\u00a77/modkit list\u00a7r - List workspaces");
        send(source, "\u00a77/modkit export <modname>\u00a7r - Export to .jar");
        return 1;
    }

    private static int setAuthor(CommandContext<CommandSourceStack> ctx) {
        ClientProjectActions.setAuthor(StringArgumentType.getString(ctx, "prefix"));
        return 1;
    }

    private static int create(CommandContext<CommandSourceStack> ctx) {
        ClientProjectActions.createWorkspace(StringArgumentType.getString(ctx, "modname"));
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<String> workspaces = WorkspaceManager.listWorkspaces();
        if (workspaces.isEmpty()) {
            send(source, "\u00a77No workspaces yet. Use /modkit to open the GUI.");
            return 1;
        }
        send(source, "\u00a7e=== Your Workspaces (" + workspaces.size() + ") ===");
        for (String name : workspaces) {
            ProjectInfo info = WorkspaceManager.loadProject(name);
            if (info != null) send(source, "\u00a77- \u00a7f" + name + " \u00a78(" + info.modId + ")");
            else send(source, "\u00a77- \u00a7f" + name + " \u00a7c(corrupt)");
        }
        return 1;
    }

    private static int export(CommandContext<CommandSourceStack> ctx) {
        String modName = StringArgumentType.getString(ctx, "modname");
        if (!WorkspaceManager.exists(modName)) {
            ctx.getSource().sendFailure(Component.literal("\u00a7c[Modkit] No workspace named '" + modName + "' found.")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }
        ClientProjectActions.exportProject(modName);
        return 1;
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
