import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemUseAnimation;

/** Optional offline check of the vanilla defaults. No client, player or save is loaded. */
public class CheckFoodTiming {
    public static void main(String[] args) throws Exception {
        var plan = JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();
        SharedConstants.tryDetectVersion();
        String version = SharedConstants.getCurrentVersion().name();
        if (!plan.get("minecraft").getAsString().equals(version)) {
            throw new IllegalStateException("Verify timing against the correct Minecraft version");
        }
        Bootstrap.bootStrap();
        var lookup = VanillaRegistries.createReloadableLookup(VanillaRegistries.createWorldLookup());
        for (var batch : BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)) {
            batch.apply();
        }
        for (var entry : plan.getAsJsonObject("foodPhrases").entrySet()) {
            var cue = entry.getValue().getAsJsonObject();
            var id = Identifier.parse(cue.get("object").getAsString().substring("item/".length()));
            var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
            var use = Objects.requireNonNull(item.components().get(DataComponents.CONSUMABLE));
            int ms = Math.round(use.consumeSeconds() * 1000);
            var expected = cue.get("words").getAsString().startsWith("喝 ")
                    ? ItemUseAnimation.DRINK : ItemUseAnimation.EAT;
            if (use.animation() != expected || ms != cue.get("useMs").getAsInt()
                    || use.consumeTicks() != cue.get("ticks").getAsInt()) {
                throw new IllegalStateException("Review use time or animation for " + id);
            }
            Bootstrap.STDOUT.printf("%s %s %s %d ticks %d ms%n",
                    version, id, use.animation(), use.consumeTicks(), ms);
        }
    }
}
