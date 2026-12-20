package org.julihyrostudio.easypipe.production.neoforge.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.api.filter.FilterMode;

import java.util.List;

/**
 * MC 1.21.1 Data Components backing portable Filter Cards (zero legacy NBT).
 */
public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ModInfo.MOD_ID);

    public static final Codec<FilterCardData> FILTER_CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("name").forGetter(FilterCardData::name),
            Codec.STRING.xmap(
                    s -> {
                        try {
                            return FilterMode.valueOf(s);
                        } catch (IllegalArgumentException e) {
                            return FilterMode.WHITELIST;
                        }
                    },
                    Enum::name
            ).fieldOf("mode").forGetter(FilterCardData::mode),
            Codec.BOOL.optionalFieldOf("match_tags", false).forGetter(FilterCardData::matchTags),
            Codec.STRING.listOf().optionalFieldOf("items", List.of()).forGetter(FilterCardData::itemIds)
    ).apply(inst, FilterCardData::new));

    public static final StreamCodec<io.netty.buffer.ByteBuf, FilterCardData> FILTER_STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, FilterCardData::name,
                    ByteBufCodecs.STRING_UTF8.map(
                            s -> {
                                try {
                                    return FilterMode.valueOf(s);
                                } catch (IllegalArgumentException e) {
                                    return FilterMode.WHITELIST;
                                }
                            },
                            Enum::name
                    ), FilterCardData::mode,
                    ByteBufCodecs.BOOL, FilterCardData::matchTags,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), FilterCardData::itemIds,
                    FilterCardData::new
            );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FilterCardData>> FILTER_DATA =
            DATA_COMPONENTS.registerComponentType(
                    "filter_data",
                    builder -> builder.persistent(FILTER_CODEC).networkSynchronized(FILTER_STREAM_CODEC)
            );

    private ModDataComponents() {
    }
}
