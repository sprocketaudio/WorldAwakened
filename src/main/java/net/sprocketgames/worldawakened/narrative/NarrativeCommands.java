package net.sprocketgames.worldawakened.narrative;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;

public final class NarrativeCommands {
    private NarrativeCommands() {}
    public static LiteralArgumentBuilder<CommandSourceStack> tree() {
        var root=Commands.literal("narrative");
        root.then(Commands.literal("preview").requires(s->s.getPlayer()!=null && net.sprocketgames.worldawakened.config.WorldAwakenedConfigService.isAuthorized(s.getPlayer())).then(Commands.argument("id",IdentifierArgument.id())
                .suggests((ctx,b)->SharedSuggestionProvider.suggestResource(Narratives.definitions().keySet(),b))
                .executes(ctx->{
                    var source=ctx.getSource();
                    if (Narratives.preview(source.getPlayerOrException(),IdentifierArgument.getId(ctx,"id"))) return 1;
                    source.sendFailure(Component.literal("Narrative unavailable. Check the ID and client version."));
                    return 0;
                })));
        root.then(Commands.literal("grant").requires(s->Commands.LEVEL_GAMEMASTERS.check(s.permissions())).then(Commands.argument("players",EntityArgument.players())
                .then(Commands.argument("id",IdentifierArgument.id())
                .suggests((ctx,b)->SharedSuggestionProvider.suggestResource(Narratives.definitions().keySet(),b))
                .executes(ctx->{
                    var id=IdentifierArgument.getId(ctx,"id");
                    int count=0;
                    for (var p:EntityArgument.getPlayers(ctx,"players")) if (Narratives.grant(p,id)) count++;
                    int total=count;
                    if (count==0) ctx.getSource().sendFailure(Component.literal("No new deliveries. Check the ID, enabled state and previous grants."));
                    else ctx.getSource().sendSuccess(()->Component.literal("Narratives queued: "+total),true);
                    return count;
                }))));
        return root;
    }
}
