package net.austizz.ultimate_auction_system.display;

import net.austizz.ultimate_auction_system.AuctionHouse;
import net.austizz.ultimate_auction_system.AuctionItem;
import net.austizz.ultimate_auction_system.AuctionState;
import net.austizz.ultimate_auction_system.DisplayAuctions;
import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.austizz.ultimate_auction_system.i18n.UasTranslations;
import net.austizz.ultimate_auction_system.registry.UasBlockEntities;
import net.austizz.ultimate_auction_system.registry.UasBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

public final class AuctionDisplayBlockEntity extends BlockEntity {
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 16;
    private static final int REFRESH_TICKS = 20;
    private static final int ROTATION_TICKS = 60;

    private UUID owner;
    private AuctionDisplayType displayType = AuctionDisplayType.HIGHEST_BID;
    private UUID manualAuction;
    private int sizeX = 1;
    private int sizeY = 1;
    private int sizeZ = 1;
    private UUID selectedAuction;
    private ItemStack displayedItem = ItemStack.EMPTY;
    private String displayedName = "";
    private String displayedPrice = "0";
    private String displayedEnd = "";
    private String displayedBidder = "";
    private int displayedCount;
    private boolean displayedBundle;
    private float modelX;
    private float modelY;
    private float modelZ;
    private float modelPitch;
    private float modelYaw;
    private float modelRoll;
    private float modelScale = 1.0F;
    private boolean spinning;
    private int rotationIndex;
    private long nextRefresh;
    private long nextRotation;
    private UUID pendingRemovePlayer;
    private long pendingRemoveUntil;
    /** Stable per-display entropy used to initialize the local RANDOM selector. */
    private long randomSeed = UUID.randomUUID().getLeastSignificantBits();
    /** Persisted SplitMix state: RANDOM displays never use the world time as their selector. */
    private long randomState = randomSeed;
    private UUID randomAuctionId;
    private long nextRandomSelection;
    private AABB bounds;
    private long endEpochSecond;
    private AuctionItem lastSelection;
    private BigDecimal lastPrice;

    public AuctionDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(UasBlockEntities.AUCTION_DISPLAY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AuctionDisplayBlockEntity display) {
        long time = level.getGameTime();
        if (time < display.nextRefresh) {
            return;
        }
        display.nextRefresh = time + REFRESH_TICKS;
        display.refresh((ServerLevel) level, time);
    }

    private void refresh(ServerLevel level, long time) {
        AuctionHouse house = UltimateAuctionSystem.auctionHouse;
        if (house == null) return;
        AuctionItem selected = select(house, time);
        if (selected == null) {
            if (selectedAuction == null && displayedItem.isEmpty()) return;
            clearDisplay();
        } else {
            boolean changed = selected != lastSelection;
            boolean rotate = selected.isBundle() && time >= nextRotation;
            if (changed || rotate) {
                rotationIndex = changed ? 0 : (rotationIndex + 1) % selected.getContentStackCount();
                nextRotation = time + ROTATION_TICKS;
                displayedItem = selected.copyContent(rotationIndex);
                selectedAuction = selected.getAuctionId();
                displayedName = selected.getDisplayTitle();
                displayedEnd = selected.getDateOfEnd().toString();
                endEpochSecond = selected.getDateOfEnd().atZone(ZoneId.systemDefault()).toEpochSecond();
                displayedBundle = selected.isBundle();
                displayedCount = displayedBundle ? selected.getContentStackCount() : displayedItem.getCount();
            }
            UUID bidderId = selected.isSealedBid() ? null : selected.getHighestBidderId();
            String bidder = bidderId == null ? "" : playerName(level, bidderId);
            var price = DisplayAuctions.publicPrice(selected);
            if (!changed && !rotate && price.equals(lastPrice) && displayedBidder.equals(bidder)) return;
            lastPrice = price;
            displayedPrice = price.stripTrailingZeros().toPlainString();
            displayedBidder = bidder;
        }
        lastSelection = selected;
        syncDisplay();
    }

    private void syncDisplay() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private AuctionItem select(AuctionHouse house, long gameTime) {
        return switch (displayType) {
            case MANUAL -> activeItem(house, manualAuction);
            case ENDING_SOON -> house.displayAuctions().endingSoon();
            case MOST_WATCHED -> house.displayAuctions().mostWatched();
            case HIGHEST_BID -> house.displayAuctions().highestBid();
            case RANDOM -> selectRandom(house, gameTime);
        };
    }

    private static AuctionItem activeItem(AuctionHouse house, UUID id) {
        AuctionItem item = house.getAuctionItem(id);
        return item != null && item.getState() == AuctionState.ACTIVE && !item.isExpired()
                && item.getContentStackCount() > 0 ? item : null;
    }

    private AuctionItem selectRandom(AuctionHouse house, long gameTime) {
        if (gameTime < nextRandomSelection) {
            AuctionItem current = activeItem(house, randomAuctionId);
            if (current != null) return current;
        }
        List<AuctionItem> active = house.displayAuctions().active();
        if (active.isEmpty()) return null;
        if (active.size() == 1 && active.getFirst().getAuctionId().equals(randomAuctionId)) return active.getFirst();

        randomState = nextRandomState(randomState);
        int index = (int) Math.floorMod(randomState, active.size());
        if (active.size() > 1 && randomAuctionId != null && randomAuctionId.equals(active.get(index).getAuctionId())) {
            randomState = nextRandomState(randomState);
            index = (int) Math.floorMod(randomState, active.size());
            if (randomAuctionId.equals(active.get(index).getAuctionId())) index = (index + 1) % active.size();
        }
        AuctionItem selected = active.get(index);
        randomAuctionId = selected.getAuctionId();
        // Desynchronise rotation times too, so placed-together displays do not refresh in lockstep.
        randomState = nextRandomState(randomState);
        nextRandomSelection = gameTime + ROTATION_TICKS + Math.floorMod(randomState, REFRESH_TICKS);
        return selected;
    }

    private static long nextRandomState(long value) {
        long mixed = value + 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ (mixed >>> 30)) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94D049BB133111EBL;
        return mixed ^ (mixed >>> 31);
    }

    private void clearDisplay() {
        selectedAuction = null;
        displayedItem = ItemStack.EMPTY;
        displayedName = "";
        displayedPrice = "0";
        displayedEnd = "";
        endEpochSecond = 0;
        displayedBidder = "";
        displayedCount = 0;
        displayedBundle = false;
    }

    public void configure(ServerPlayer player, AuctionDisplayType type, int x, int y, int z, UUID auctionId) {
        owner = player.getUUID();
        displayType = type == null ? AuctionDisplayType.HIGHEST_BID : type;
        sizeX = clamp(x); sizeY = clamp(y); sizeZ = clamp(z);
        manualAuction = auctionId;
        randomSeed = nextRandomState(randomSeed ^ worldPosition.asLong() ^ player.getUUID().getLeastSignificantBits());
        randomState = randomSeed;
        randomAuctionId = null;
        nextRandomSelection = 0L;
        bounds = null;
        nextRefresh = 0;
        syncDisplay();
    }

    public AABB bounds() {
        if (bounds == null) {
            bounds = new AABB(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    worldPosition.getX() + sizeX, worldPosition.getY() + sizeY, worldPosition.getZ() + sizeZ);
        }
        return bounds;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !isRemoved()) DisplayTargets.of(level).add(this);
    }

    @Override
    public void setRemoved() {
        if (level != null) DisplayTargets.of(level).remove(this);
        super.setRemoved();
    }

    private static String playerName(ServerLevel level, UUID playerId) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerId);
        return player == null ? playerId.toString().substring(0, 8) : player.getGameProfile().getName();
    }

    public InteractionResult use(net.minecraft.world.entity.player.Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        if (serverPlayer.isShiftKeyDown()) removeOrWarn(serverPlayer);
        else openAuction(serverPlayer);
        return InteractionResult.SUCCESS;
    }

    public void loadItemConfiguration(ServerPlayer player, CompoundTag tag) {
        configure(player, AuctionDisplayType.fromToken(tag.getString("Type")), tag.getInt("SizeX"), tag.getInt("SizeY"), tag.getInt("SizeZ"),
                tag.hasUUID("ManualAuction") ? tag.getUUID("ManualAuction") : null);
    }

    private static int clamp(int size) { return Math.max(MIN_SIZE, Math.min(MAX_SIZE, size)); }
    public UUID owner() { return owner; }
    public AuctionDisplayType displayType() { return displayType; }
    public UUID manualAuction() { return manualAuction; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
    public UUID selectedAuction() { return selectedAuction; }
    public ItemStack displayedItem() { return displayedItem; }
    public String displayedName() { return displayedName; }
    public String displayedPrice() { return displayedPrice; }
    public String formattedDisplayedPrice() { return "$" + displayedPrice; }
    public long endEpochSecond() { return endEpochSecond; }
    public String displayedEnd() { return displayedEnd; }
    public String displayedBidder() { return displayedBidder; }
    public int displayedCount() { return displayedCount; }
    public boolean displayedBundle() { return displayedBundle; }
    public float modelX() { return modelX; }
    public float modelY() { return modelY; }
    public float modelZ() { return modelZ; }
    public float modelPitch() { return modelPitch; }
    public float modelYaw() { return modelYaw; }
    public float modelRoll() { return modelRoll; }
    public float modelScale() { return modelScale; }
    public boolean spinning() { return spinning; }

    public boolean applyTransform(ServerPlayer player, float x, float y, float z,
                                  float pitch, float yaw, float roll, float scale, boolean spinning) {
        if (!canRemove(player)) return false;
        x = clamp(x, -2.0F, 2.0F);
        y = clamp(y, -2.0F, 2.0F);
        z = clamp(z, -2.0F, 2.0F);
        pitch = normalizeAngle(pitch);
        yaw = normalizeAngle(yaw);
        roll = normalizeAngle(roll);
        scale = clamp(scale, 0.1F, 4.0F);
        if (modelX == x && modelY == y && modelZ == z && modelPitch == pitch && modelYaw == yaw
                && modelRoll == roll && modelScale == scale && this.spinning == spinning) return true;
        modelX = x;
        modelY = y;
        modelZ = z;
        modelPitch = pitch;
        modelYaw = yaw;
        modelRoll = roll;
        modelScale = scale;
        this.spinning = spinning;
        syncDisplay();
        return true;
    }

    private static float clamp(float value, float min, float max) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }

    private static float normalizeAngle(float value) {
        if (!Float.isFinite(value)) return 0.0F;
        return ((value % 360.0F) + 360.0F) % 360.0F;
    }

    public void openAuction(ServerPlayer player) {
        if (selectedAuction == null) {
            player.sendSystemMessage(UasTranslations.tr("This auction display has no active auction.").withStyle(ChatFormatting.YELLOW));
            return;
        }
        net.austizz.ultimate_auction_system.network.UasPayloads.openAuctionHouse(player, selectedAuction);
    }

    public void removeOrWarn(ServerPlayer player) {
        if (!canRemove(player)) {
            player.sendSystemMessage(UasTranslations.tr("Only the owner or an operator can remove this auction display.").withStyle(ChatFormatting.RED));
            return;
        }
        long now = level == null ? 0 : level.getGameTime();
        if (player.getUUID().equals(pendingRemovePlayer) && now <= pendingRemoveUntil) {
            ItemStack returned = new ItemStack(UasBlocks.AUCTION_DISPLAY.get());
            CompoundTag configuration = new CompoundTag();
            configuration.putString("id", UltimateAuctionSystem.MODID + ":auction_display");
            configuration.putString("Type", displayType.name());
            configuration.putInt("SizeX", sizeX); configuration.putInt("SizeY", sizeY); configuration.putInt("SizeZ", sizeZ);
            configuration.putFloat("ModelX", modelX); configuration.putFloat("ModelY", modelY); configuration.putFloat("ModelZ", modelZ);
            configuration.putFloat("ModelPitch", modelPitch); configuration.putFloat("ModelYaw", modelYaw); configuration.putFloat("ModelRoll", modelRoll);
            configuration.putFloat("ModelScale", modelScale); configuration.putBoolean("Spinning", spinning);
            if (manualAuction != null) configuration.putUUID("ManualAuction", manualAuction);
            returned.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(configuration));
            if (!player.getInventory().add(returned)) player.drop(returned, false);
            level.destroyBlock(worldPosition, false);
            return;
        }
        pendingRemovePlayer = player.getUUID();
        pendingRemoveUntil = now + 100;
        player.sendSystemMessage(UasTranslations.tr("Warning: shift-right-click again within 5 seconds to remove this auction display.").withStyle(ChatFormatting.YELLOW));
    }

    public boolean canRemove(ServerPlayer player) { return player.hasPermissions(2) || player.getUUID().equals(owner); }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        displayType = AuctionDisplayType.fromToken(tag.getString("Type"));
        manualAuction = tag.hasUUID("ManualAuction") ? tag.getUUID("ManualAuction") : null;
        sizeX = clamp(tag.getInt("SizeX")); sizeY = clamp(tag.getInt("SizeY")); sizeZ = clamp(tag.getInt("SizeZ"));
        selectedAuction = tag.hasUUID("SelectedAuction") ? tag.getUUID("SelectedAuction") : null;
        displayedName = tag.getString("Name"); displayedPrice = tag.getString("Price"); displayedEnd = tag.getString("End");
        displayedBidder = tag.getString("Bidder");
        displayedCount = tag.getInt("Count");
        displayedBundle = tag.getBoolean("Bundle");
        modelX = tag.getFloat("ModelX"); modelY = tag.getFloat("ModelY"); modelZ = tag.getFloat("ModelZ");
        modelPitch = tag.getFloat("ModelPitch"); modelYaw = tag.getFloat("ModelYaw"); modelRoll = tag.getFloat("ModelRoll");
        modelScale = tag.contains("ModelScale") ? clamp(tag.getFloat("ModelScale"), 0.1F, 4.0F) : 1.0F;
        spinning = tag.getBoolean("Spinning");
        randomSeed = tag.contains("RandomSeed") ? tag.getLong("RandomSeed") : UUID.randomUUID().getLeastSignificantBits();
        randomState = tag.contains("RandomState") ? tag.getLong("RandomState")
                : nextRandomState(randomSeed ^ worldPosition.asLong());
        randomAuctionId = tag.hasUUID("RandomAuction") ? tag.getUUID("RandomAuction") : null;
        nextRandomSelection = tag.getLong("NextRandomSelection");
        displayedItem = tag.contains("Item") ? ItemStack.parseOptional(registries, tag.getCompound("Item")) : ItemStack.EMPTY;
        endEpochSecond = tag.getLong("EndEpochSecond");
        bounds = null;
        lastSelection = null;
        nextRefresh = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("Type", displayType.name()); tag.putInt("SizeX", sizeX); tag.putInt("SizeY", sizeY); tag.putInt("SizeZ", sizeZ);
        if (manualAuction != null) tag.putUUID("ManualAuction", manualAuction);
        if (selectedAuction != null) tag.putUUID("SelectedAuction", selectedAuction);
        tag.putString("Name", displayedName); tag.putString("Price", displayedPrice); tag.putString("End", displayedEnd); tag.putInt("Count", displayedCount);
        tag.putString("Bidder", displayedBidder);
        tag.putLong("EndEpochSecond", endEpochSecond);
        tag.putBoolean("Bundle", displayedBundle);
        tag.putFloat("ModelX", modelX); tag.putFloat("ModelY", modelY); tag.putFloat("ModelZ", modelZ);
        tag.putFloat("ModelPitch", modelPitch); tag.putFloat("ModelYaw", modelYaw); tag.putFloat("ModelRoll", modelRoll);
        tag.putFloat("ModelScale", modelScale); tag.putBoolean("Spinning", spinning);
        tag.putLong("RandomSeed", randomSeed);
        tag.putLong("RandomState", randomState);
        if (randomAuctionId != null) tag.putUUID("RandomAuction", randomAuctionId);
        tag.putLong("NextRandomSelection", nextRandomSelection);
        if (!displayedItem.isEmpty()) tag.put("Item", displayedItem.save(registries));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
