package net.austizz.ultimate_auction_system.client;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Render-thread only. Keep the geometry in local space and move it with the model-view matrix. */
final class DisplayMeshBatch<K> {
    private final Map<K, Mesh> meshes = new HashMap<>();
    private final Map<RenderType, Batch> batches = new LinkedHashMap<>();
    private long frame;

    void submit(K key, PoseStack.Pose pose, Consumer<MultiBufferSource> bake) {
        Mesh mesh = meshes.get(key);
        if (mesh == null) {
            mesh = new Mesh(bake);
            meshes.put(key, mesh);
        }
        mesh.lastUsed = frame;
        for (Part part : mesh.parts) {
            Batch batch = batches.computeIfAbsent(part.type, ignored -> new Batch());
            batch.lastUsed = frame;
            batch.add(part.buffer, pose);
        }
    }

    void flush() {
        batches.forEach((type, batch) -> batch.drawAll(type));
        // Keep recently culled labels, but release obsolete countdowns and unloaded displays.
        if (++frame % 60 == 0) {
            meshes.values().removeIf(mesh -> {
                if (frame - mesh.lastUsed < 60) return false;
                mesh.close();
                return true;
            });
            batches.values().removeIf(batch -> frame - batch.lastUsed >= 60);
        }
    }

    void clear() {
        meshes.values().forEach(Mesh::close);
        meshes.clear();
        batches.clear();
    }

    private record Part(RenderType type, VertexBuffer buffer) {}

    private static final class Mesh {
        final List<Part> parts = new ArrayList<>();
        long lastUsed;

        Mesh(Consumer<MultiBufferSource> bake) {
            // Different glyphs can live on different texture pages, especially with resource packs.
            Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
            List<ByteBufferBuilder> scratch = new ArrayList<>();
            try {
                bake.accept(type -> builders.computeIfAbsent(type, t -> {
                    ByteBufferBuilder bytes = new ByteBufferBuilder(16384);
                    scratch.add(bytes);
                    return new BufferBuilder(bytes, t.mode(), t.format());
                }));
                builders.forEach((type, builder) -> {
                    MeshData data = builder.build();
                    if (data == null) return;
                    VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    parts.add(new Part(type, buffer));
                    buffer.bind();
                    buffer.upload(data);
                });
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            } finally {
                VertexBuffer.unbind();
                scratch.forEach(ByteBufferBuilder::close);
            }
        }

        void close() {
            for (Part part : parts) part.buffer.close();
        }
    }

    private static final class Draw {
        final Matrix4f matrix = new Matrix4f();
        final Matrix3f normal = new Matrix3f();
        VertexBuffer buffer;
    }

    private static final class Batch {
        private final List<Draw> draws = new ArrayList<>();
        private int size;
        private long lastUsed;
        private final Vector3f light0 = new Vector3f();
        private final Vector3f light1 = new Vector3f();
        private final Vector3f rotated = new Vector3f();

        // Vanilla lights local normals. Rotating each light by the inverse display rotation
        // gives the same dot product as rotating every normal in a spinning item's mesh.
        private void rotateLight(Uniform uniform, Vector3f direction, Matrix3f normal) {
            if (uniform == null) return;
            uniform.set(normal.transformTranspose(direction, rotated));
            uniform.upload();
        }

        void add(VertexBuffer buffer, PoseStack.Pose pose) {
            if (size == draws.size()) draws.add(new Draw());
            Draw draw = draws.get(size++);
            draw.buffer = buffer;
            draw.matrix.set(RenderSystem.getModelViewMatrix()).mul(pose.pose());
            draw.normal.set(pose.normal());
        }

        void drawAll(RenderType type) {
            if (size == 0) return;
            type.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            try {
                shader.setDefaultUniforms(type.mode(), draws.getFirst().matrix,
                        RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
                shader.apply();
                if (shader.LIGHT0_DIRECTION != null) light0.set(0, shader.LIGHT0_DIRECTION.getFloatBuffer());
                if (shader.LIGHT1_DIRECTION != null) light1.set(0, shader.LIGHT1_DIRECTION.getFloatBuffer());
                for (int i = 0; i < size; i++) {
                    Draw draw = draws.get(i);
                    if (shader.MODEL_VIEW_MATRIX != null) {
                        shader.MODEL_VIEW_MATRIX.set(draw.matrix);
                        shader.MODEL_VIEW_MATRIX.upload();
                    }
                    rotateLight(shader.LIGHT0_DIRECTION, light0, draw.normal);
                    rotateLight(shader.LIGHT1_DIRECTION, light1, draw.normal);
                    draw.buffer.bind();
                    draw.buffer.draw();
                    draw.buffer = null;
                }
            } finally {
                size = 0;
                VertexBuffer.unbind();
                shader.clear();
                type.clearRenderState();
            }
        }
    }
}
