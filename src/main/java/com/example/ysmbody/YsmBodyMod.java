package com.example.ysmbody;

import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.data.PlayerBodyAttachment;
import com.example.ysmbody.data.TotemBindingData;
import com.example.ysmbody.effect.BlockageEffect;
import com.example.ysmbody.effect.ExcretionEffect;
import com.example.ysmbody.entity.BodyEntity;
import com.example.ysmbody.item.BodyShellItem;
import com.example.ysmbody.item.MysticTotemItem;
import com.example.ysmbody.item.SoulSalvageItem;
import com.example.ysmbody.item.WonderTotemItem;
import com.example.ysmbody.network.NetworkHandler;
import com.example.ysmbody.recipe.WonderTotemRecipe;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(YsmBodyMod.MODID)
public class YsmBodyMod {
    public static final String MODID = "ysmbody";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);
    public static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    public static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BodyContents>> BODY_CONTENTS =
            DATA_COMPONENTS.registerComponentType("body_contents", builder -> builder
                    .persistent(BodyContents.CODEC)
                    .networkSynchronized(BodyContents.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TotemBindingData>> TOTEM_BINDING =
            DATA_COMPONENTS.registerComponentType("totem_binding", builder -> builder
                    .persistent(TotemBindingData.CODEC)
                    .networkSynchronized(TotemBindingData.STREAM_CODEC));

    public static final DeferredItem<BodyShellItem> BODY_SHELL =
            ITEMS.register("body_shell", () -> new BodyShellItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    // Hidden items (not in CreativeModeTab, no tooltips)
    public static final DeferredItem<MysticTotemItem> MYSTIC_TOTEM =
            ITEMS.register("mystic_totem", () -> new MysticTotemItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<WonderTotemItem> WONDER_TOTEM =
            ITEMS.register("wonder_totem", () -> new WonderTotemItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<SoulSalvageItem> SOUL_SALVAGE =
            ITEMS.register("soul_salvage", () -> new SoulSalvageItem(new Item.Properties().stacksTo(16)));

    public static final DeferredHolder<EntityType<?>, EntityType<BodyEntity>> BODY_ENTITY =
            ENTITIES.register("body_entity", () -> EntityType.Builder.<BodyEntity>of(BodyEntity::new, MobCategory.MISC)
                    .sized(1.4F, 0.55F)
                    .fireImmune()
                    .clientTrackingRange(24)
                    .build("body_entity"));

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerBodyAttachment>> PLAYER_BODY =
            ATTACHMENTS.register("player_body", () -> AttachmentType.serializable(PlayerBodyAttachment::new).copyOnDeath().build());

    // Mob Effects: Blockage (阻塞) & Excretion countdown (人格排泄)
    public static final DeferredHolder<MobEffect, BlockageEffect> BLOCKAGE_EFFECT =
            MOB_EFFECTS.register("blockage", BlockageEffect::new);

    public static final DeferredHolder<MobEffect, ExcretionEffect> EXCRETION_EFFECT =
            MOB_EFFECTS.register("excretion_trigger", ExcretionEffect::new);

    // Personality Excretion Potion (5s Blindness II + 5s Nausea + 5s Excretion trigger)
    public static final DeferredHolder<Potion, Potion> PERSONALITY_EXCRETION_POTION =
            POTIONS.register("personality_excretion", () -> new Potion("personality_excretion",
                    new MobEffectInstance(MobEffects.BLINDNESS, 100, 1),
                    new MobEffectInstance(MobEffects.CONFUSION, 100, 0),
                    new MobEffectInstance(EXCRETION_EFFECT, 100, 0)
            ));

    // Hidden custom crafting recipe for Wonder Totem (invisible to JEI and Recipe Book)
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<WonderTotemRecipe>> WONDER_TOTEM_RECIPE =
            RECIPE_SERIALIZERS.register("wonder_totem_crafting", () -> new SimpleCraftingRecipeSerializer<>(WonderTotemRecipe::new));

    public YsmBodyMod(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        ENTITIES.register(modEventBus);
        DATA_COMPONENTS.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        MOB_EFFECTS.register(modEventBus);
        POTIONS.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);

        modEventBus.addListener(NetworkHandler::register);
        modEventBus.addListener(this::addCreative);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(SOUL_SALVAGE);
        }
    }
}
