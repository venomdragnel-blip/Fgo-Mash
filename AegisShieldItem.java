package ua.mod.aegis;

import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import java.util.function.Consumer;

public class AegisShieldItem extends ShieldItem {
    public AegisShieldItem(Properties props) { super(props); }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(ua.mod.aegis.client.Poses.EXTENSIONS);
    }
}
