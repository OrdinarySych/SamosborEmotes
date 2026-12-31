package ru.samosbor.emotes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * Pool of independent baked player rigs (wide & slim).
 * GuiRenderer defers PiP rendering until after extractRenderState finishes,
 * so every visible sector MUST use its own distinct SlotRig instance.
 */
public final class PlayerRigPool {
    public static final int MAX_SLOTS = 12;

    public static final class SlotRig {
        public final Model.Simple model;
        public final ModelPart root;
        public final ModelPart head;
        public final ModelPart hat;
        public final ModelPart body;
        public final ModelPart jacket;
        public final ModelPart rightArm;
        public final ModelPart rightSleeve;
        public final ModelPart leftArm;
        public final ModelPart leftSleeve;
        public final ModelPart rightLeg;
        public final ModelPart rightPants;
        public final ModelPart leftLeg;
        public final ModelPart leftPants;

        SlotRig(EntityModelSet entityModels, boolean slim) {
            this.root = entityModels.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
            this.model = new Model.Simple(this.root, RenderTypes::entityTranslucent);
            this.head = this.root.getChild("head");
            this.hat = this.head.getChild("hat");
            this.body = this.root.getChild("body");
            this.jacket = this.body.getChild("jacket");
            this.rightArm = this.root.getChild("right_arm");
            this.rightSleeve = this.rightArm.getChild("right_sleeve");
            this.leftArm = this.root.getChild("left_arm");
            this.leftSleeve = this.leftArm.getChild("left_sleeve");
            this.rightLeg = this.root.getChild("right_leg");
            this.rightPants = this.rightLeg.getChild("right_pants");
            this.leftLeg = this.root.getChild("left_leg");
            this.leftPants = this.leftLeg.getChild("left_pants");
        }

        public void resetPose() {
            for (ModelPart part : root.getAllParts()) {
                part.resetPose();
            }
        }

        public void syncOuterLayers(Minecraft mc) {
            if (mc == null || mc.options == null) return;
            hat.visible = mc.options.isModelPartEnabled(PlayerModelPart.HAT);
            jacket.visible = mc.options.isModelPartEnabled(PlayerModelPart.JACKET);
            leftSleeve.visible = mc.options.isModelPartEnabled(PlayerModelPart.LEFT_SLEEVE);
            rightSleeve.visible = mc.options.isModelPartEnabled(PlayerModelPart.RIGHT_SLEEVE);
            leftPants.visible = mc.options.isModelPartEnabled(PlayerModelPart.LEFT_PANTS_LEG);
            rightPants.visible = mc.options.isModelPartEnabled(PlayerModelPart.RIGHT_PANTS_LEG);
        }
    }

    private EntityModelSet bakedFrom;
    private SlotRig[] wide;
    private SlotRig[] slim;

    public SlotRig get(Minecraft mc, int slotIndex, boolean isSlim) {
        EntityModelSet current = mc.getEntityModels();
        if (bakedFrom != current || wide == null || slim == null) {
            bakedFrom = current;
            wide = new SlotRig[MAX_SLOTS];
            slim = new SlotRig[MAX_SLOTS];
            for (int i = 0; i < MAX_SLOTS; i++) {
                wide[i] = new SlotRig(current, false);
                slim[i] = new SlotRig(current, true);
            }
        }
        int safe = Math.clamp(slotIndex, 0, MAX_SLOTS - 1);
        SlotRig rig = isSlim ? slim[safe] : wide[safe];
        rig.syncOuterLayers(mc);
        return rig;
    }
}
