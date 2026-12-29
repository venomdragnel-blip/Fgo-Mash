package ua.mod.aegis.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public class Poses {
    /** Обидві руки: замах угору, потім удар униз. */
    public static final HumanoidModel.ArmPose SLAM = HumanoidModel.ArmPose.create("AEGIS_SLAM", true,
            (model, entity, arm) -> {
                float t = ClientEvents.age(entity);
                float x;
                if (t < 15) x = Mth.lerp(t / 15f, 0f, -2.9f);        // підняти
                else if (t < 20) x = Mth.lerp((t - 15) / 5f, -2.9f, -0.6f); // вдарити
                else x = -0.6f;                                       // тримати
                model.rightArm.xRot = x;
                model.leftArm.xRot = x;
                model.rightArm.yRot = -0.35f;
                model.leftArm.yRot = 0.35f;
            });

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            return ClientEvents.age(entity) >= 0 ? SLAM : null;
        }
    };
}
