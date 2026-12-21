package dev.lycoriscreative.codextooltips;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import dev.lycoriscreative.codextooltips.client.CodexClient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

/** Codex Tooltips: tooltips con marco por rareza, rango, gemas, durabilidad y comparación. Solo cliente. */
@Mod(CodexTooltips.MODID)
public class CodexTooltips {

    public static final String MODID = "codextooltips";
    public static final Logger LOGGER = LogManager.getLogger("Codex Tooltips");

    public CodexTooltips() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CodexConfig.SPEC);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> CodexClient::init);
    }
}
