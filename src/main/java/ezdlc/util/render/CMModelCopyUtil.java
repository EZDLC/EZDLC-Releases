package ezdlc.util.render;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.mixin.DisplayEntityAccessor;
import ezdlc.mixin.ItemRenderStateAccessor;
import ezdlc.mixin.LayerRenderStateAccessor;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CMModelCopyUtil implements IMinecraft {

    public record SavedPart(
            Vec3d pos,
            Matrix4f localMatrix,
            List<BakedQuad> quads,
            Identifier textureId,
            ItemDisplayContext displayContext
    ) {
    }

    private CMModelCopyUtil() {
    }

    public static List<SavedPart> captureParts(CMPlayer target) {
        if (mc.world == null || mc.player == null || target == null) return Collections.emptyList();

        List<SavedPart> savedParts = new ArrayList<>();
        List<DisplayEntity.ItemDisplayEntity> partsList = new ArrayList<>();

        if (target.getItemDisplay() != null) {
            partsList.add(target.getItemDisplay());
        }

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData != null && cmData.getPlayerTracker() != null) {
            List<DisplayEntity.ItemDisplayEntity> trackedParts = cmData.getPlayerTracker().getPlayerParts().get(target.getUuid());
            if (trackedParts != null) {
                for (DisplayEntity.ItemDisplayEntity display : trackedParts) {
                    if (display != null && !partsList.contains(display)) {
                        partsList.add(display);
                    }
                }
            }
        }

        DisplayEntity.ItemDisplayEntity rootDisplay = target.getItemDisplay();
        Vec3d playerOrigin = rootDisplay != null
                ? rootDisplay.getEntityPos()
                : (target.getCleanPos() != null ? target.getCleanPos() : target.getPos());

        for (DisplayEntity.ItemDisplayEntity display : partsList) {
            if (display == null) continue;

            Vec3d partPos;
            if (rootDisplay != null) {
                Vec3d diff = display.getEntityPos().subtract(rootDisplay.getEntityPos());
                partPos = playerOrigin.add(diff);
            } else {
                partPos = display.getEntityPos();
            }

            float yaw = display.getYaw();
            float pitch = display.getPitch();

            DisplayEntity.BillboardMode billboardMode = DisplayEntity.BillboardMode.FIXED;
            DisplayEntity.RenderState rs = display.getRenderState();
            if (rs != null && rs.billboardConstraints() != null) {
                billboardMode = rs.billboardConstraints();
            }

            Quaternionf billboard = new Quaternionf();
            if (billboardMode == DisplayEntity.BillboardMode.FIXED || billboardMode == null) {
                billboard.rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(pitch), 0.0f);
            } else if (billboardMode == DisplayEntity.BillboardMode.HORIZONTAL) {
                float camPitch = mc.gameRenderer.getCamera() != null ? mc.gameRenderer.getCamera().getPitch() : 0.0f;
                billboard.rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(-camPitch), 0.0f);
            } else if (billboardMode == DisplayEntity.BillboardMode.VERTICAL) {
                float camYaw = mc.gameRenderer.getCamera() != null ? mc.gameRenderer.getCamera().getYaw() : 0.0f;
                billboard.rotationYXZ((float) Math.toRadians(-(camYaw - 180.0f)), (float) Math.toRadians(pitch), 0.0f);
            } else if (billboardMode == DisplayEntity.BillboardMode.CENTER) {
                float camYaw = mc.gameRenderer.getCamera() != null ? mc.gameRenderer.getCamera().getYaw() : 0.0f;
                float camPitch = mc.gameRenderer.getCamera() != null ? mc.gameRenderer.getCamera().getPitch() : 0.0f;
                billboard.rotationYXZ((float) Math.toRadians(-(camYaw - 180.0f)), (float) Math.toRadians(-camPitch), 0.0f);
            }

            AffineTransformation transform = ((DisplayEntityAccessor) display).invokeGetTransformation(display.getDataTracker());
            Matrix4f affineMatrix = transform != null ? new Matrix4f(transform.getMatrix()) : new Matrix4f();

            ItemStack stack = display.getItemStack();
            if (stack == null || stack.isEmpty()) {
                if (display.getData() != null && display.getData().itemStack() != null) {
                    stack = display.getData().itemStack();
                }
            }
            if (stack == null || stack.isEmpty()) continue;

            ItemDisplayContext displayContext = ItemDisplayContext.NONE;
            if (display.getData() != null && display.getData().itemTransform() != null) {
                displayContext = display.getData().itemTransform();
            }

            ItemRenderState itemRenderState = new ItemRenderState();
            mc.getItemModelManager().updateForNonLivingEntity(itemRenderState, stack, displayContext, display);

            ItemRenderStateAccessor accessor = (ItemRenderStateAccessor) itemRenderState;
            int layerCount = accessor.getLayerCount();
            ItemRenderState.LayerRenderState[] layers = accessor.getLayers();

            if (layers != null && layerCount > 0) {
                for (int i = 0; i < layerCount; i++) {
                    ItemRenderState.LayerRenderState layer = layers[i];
                    LayerRenderStateAccessor layerAccessor = (LayerRenderStateAccessor) layer;
                    List<BakedQuad> quads = layerAccessor.getQuads();
                    if (quads == null || quads.isEmpty()) continue;

                    Identifier textureId = null;
                    for (BakedQuad q : quads) {
                        if (q != null && q.sprite() != null) {
                            textureId = q.sprite().getAtlasId();
                            break;
                        }
                    }
                    if (textureId == null) {
                        textureId = SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
                    }

                    Transformation layerTransform = layerAccessor.getTransform();

                    MatrixStack ms = new MatrixStack();
                    ms.multiply(billboard);
                    ms.multiplyPositionMatrix(affineMatrix);
                    ms.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.PI));
                    if (layerTransform != null) {
                        layerTransform.apply(displayContext.isLeftHand(), ms.peek());
                    }

                    Matrix4f localMatrix = new Matrix4f(ms.peek().getPositionMatrix());

                    savedParts.add(new SavedPart(
                            partPos,
                            localMatrix,
                            new ArrayList<>(quads),
                            textureId,
                            displayContext
                    ));
                }
            }
        }
        return savedParts;
    }

    public static List<SavedPart> interpolateParts(List<SavedPart> olderParts, List<SavedPart> newerParts, double factor) {
        if (olderParts == null || newerParts == null
                || olderParts.isEmpty() || olderParts.size() != newerParts.size()) {
            return Collections.emptyList();
        }
        List<SavedPart> parts = new ArrayList<>(newerParts.size());
        float f = (float) factor;
        for (int i = 0; i < newerParts.size(); i++) {
            SavedPart oldPart = olderParts.get(i);
            SavedPart newPart = newerParts.get(i);
            Vec3d lerpedPartPos = oldPart.pos().lerp(newPart.pos(), factor);
            Matrix4f lerpedMatrix = new Matrix4f(oldPart.localMatrix()).lerp(newPart.localMatrix(), f);
            parts.add(new SavedPart(lerpedPartPos, lerpedMatrix, newPart.quads(), newPart.textureId(), newPart.displayContext()));
        }
        return parts;
    }
}
