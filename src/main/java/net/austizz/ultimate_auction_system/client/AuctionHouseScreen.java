package net.austizz.ultimate_auction_system.client;

import net.austizz.ultimate_auction_system.AuctionCategory;
import net.austizz.ultimate_auction_system.AuctionItem;
import net.austizz.ultimate_auction_system.AuctionSort;
import net.austizz.ultimate_auction_system.banking.UasMoneyFormatter;
import net.austizz.ultimate_auction_system.network.AuctionAdminActionPayload;
import net.austizz.ultimate_auction_system.network.AuctionAdminDashboardPayload;
import net.austizz.ultimate_auction_system.network.MarketRequestPayload;
import net.austizz.ultimate_auction_system.network.AuctionActionPayload;
import net.austizz.ultimate_auction_system.network.AuctionAccountSummary;
import net.austizz.ultimate_auction_system.network.AuctionBidSummary;
import net.austizz.ultimate_auction_system.network.AuctionDeliverySummary;
import net.austizz.ultimate_auction_system.network.AuctionEntrySummary;
import net.austizz.ultimate_auction_system.network.AuctionModFilterSummaryPayload;
import net.austizz.ultimate_auction_system.network.AuctionPendingListingSummary;
import net.austizz.ultimate_auction_system.network.AuctionSavedSearchPayload;
import net.austizz.ultimate_auction_system.network.AuctionSnapshotPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.network.PacketDistributor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;

public class AuctionHouseScreen extends Screen {
    private static final int SEARCH_REFRESH_DEBOUNCE_TICKS = 4;
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final int HELP_TOOLTIP_TEXT_WIDTH = 220;

    private record DatePickerLayout(int cell,
                                    int calendarWidth,
                                    int calendarX,
                                    int monthY,
                                    int weekdayY,
                                    int dayTop,
                                    int timeX,
                                    int timeY,
                                    int timeWidth,
                                    int actionY) {
    }

    private record RowAction(String label, AuctionButton.Style style, Consumer<AuctionButton> onPress, boolean active) {
        private RowAction(String label, AuctionButton.Style style, Consumer<AuctionButton> onPress) {
            this(label, style, onPress, true);
        }
    }

    private record ModOption(String modId, String displayName, int activeAuctionCount) {
    }

    private record ChartMetric(String label, int color, BigDecimal value, String display) {
    }

    private record DashboardSection(String title, List<AuctionEntrySummary> entries) {
    }

    private enum Tab {
        DASHBOARD("Dashboard"),
        BROWSE("Browse"),
        MY_BIDS("My Bids"),
        MY_AUCTIONS("My Auctions");

        private final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private enum AdminSection {
        OVERVIEW("Overview"),
        AUCTIONS("Auctions"),
        PLAYERS("Players"),
        ECONOMY("Economy"),
        MODERATION("Moderation"),
        SUSPICION("Suspicion"),
        BANNED_ITEMS("Banned Items"),
        RECOVERY("Recovery"),
        AUDIT("Audit");

        private final String label;

        AdminSection(String label) {
            this.label = label;
        }
    }

    private enum Modal {
        NONE, MARKET,
        BID, BUYOUT, CANCEL_LISTING,
        PICK_ITEMS, CREATE,
        RELIST,
        CONFIRM_CREATE,
        DATE_PICKER,
        BIDS,
        DELIVERY,
        FILTER,
        MOD_FILTER,
        CONTENTS,
        ACCOUNT_SELECTOR,
        ADMIN_PLAYER, ADMIN_FORCE_CANCEL
    }

    private MarketPanel tools;
    private Modal marketReturn;
    private static int marketRequest;
    private AuctionSnapshotPayload payload;
    private Tab activeTab = Tab.BROWSE;
    private AdminSection adminSection = AdminSection.OVERVIEW;
    private Modal modal = Modal.NONE;
    private AuctionEntrySummary selectedAuction;
    private int selectedInventorySlot = -1;
    private List<Integer> selectedInventorySlots = new ArrayList<>();
    private int auctionScroll = 0;
    private AuctionCategory category = AuctionCategory.ALL;
    private AuctionSort sort = AuctionSort.ENDING_SOON;
    private long maxHoursLeft = 0L;
    private String searchDraft = "";
    private String minPriceDraft = "";
    private String maxPriceDraft = "";
    private String startingBidDraft = "";
    private String buyoutDraft = "";
    private String reserveDraft = "";
    private String bidDraft = "";
    private UUID selectedAccountId;
    private List<DashboardSection> cachedDashboard;
    private long dashboardSecond;
    private AuctionEntrySummary cachedBidEntry;
    private List<AuctionBidSummary> cachedBids;

    private final List<MarketCard> cards = new ArrayList<>();
    private MarketLayout market;
    private boolean listView;
    private int dashboardIndex;
    private int personalFilter;
    private String personalSearch = "";
    private AuctionEditBox personalBox;
    private boolean updatePersonal;

    private int marketPage;
    private int pageCount;
    private int marketCount;
    private ItemStack hoveredItem;
    private int deliveryScroll;
    private int confirmationScroll;
    private List<String> receiptDescription = List.of();

    private Modal accountSelectorReturnModal = Modal.NONE;
    private Modal datePickerReturnModal = Modal.CREATE;
    private UUID bidReviewAuctionId;
    private String bidReviewAmount = "";
    private boolean bidReviewFresh = false;
    private boolean bidReviewPending = false;
    private String bundleTitleDraft = "";
    private String descriptionDraft = "";
    private boolean sealedBidDraft = false;
    private String selectedModId = "";
    private String pendingModId = "";
    private String modSearchDraft = "";
    private String savedSearchNameDraft = "";
    private String adminSearchDraft = "";
    private String adminBannedEntryDraft = "";
    private String adminBanReasonDraft = "";
    private String adminBanExpiryDraft = "";
    private String adminForceCancelReasonDraft = "";
    private UUID selectedAdminPlayerId;
    private boolean adminBlockCreate = true;
    private boolean adminBlockBid = true;
    private boolean adminBlockBuyout = true;
    private boolean adminBlockWatch = true;
    private LocalDate selectedEndDate = LocalDate.now().plusDays(1);
    private int selectedEndHour = 12;
    private int selectedEndMinute = 0;
    private YearMonth calendarMonth = YearMonth.now();

    private EditBox searchBox;
    private EditBox minPriceBox;
    private EditBox maxPriceBox;
    private EditBox bidBox;
    private AuctionEditBox startingBidBox;
    private AuctionEditBox buyoutBox;
    private AuctionEditBox reserveBox;
    private AuctionButton listingSubmit;
    private String priceError;
    private EditBox bundleTitleBox;
    private AuctionTextArea descriptionBox;
    private EditBox endHourBox;
    private EditBox endMinuteBox;
    private EditBox modSearchBox;
    private EditBox savedSearchNameBox;
    private EditBox adminSearchBox;
    private EditBox adminBannedEntryBox;
    private EditBox adminBanReasonBox;
    private EditBox adminBanExpiryBox;
    private EditBox adminForceCancelReasonBox;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private AdminLayout adminLayout;
    private AuctionScrollBar scrollBar;
    private AuctionScrollBar draggedBar;
    private Modal dragModal;
    private double grabOffset;
    private boolean updateAdminSearch;
    private int contentLeft;
    private int contentTop;
    private int contentWidth;
    private int contentHeight;
    private int inventoryGridLeft;
    private int inventoryGridTop;
    private int createScroll = 0;
    private int filterScroll = 0;
    private int bidsScroll = 0;
    private List<Component> detailLines = List.of();
    private boolean bidFromDetails;
    private LocalDateTime endBeforePicker;
    private AuctionButton applyDate;
    private final Set<AbstractWidget> scrollingWidgets = new HashSet<>();
    private int modScroll = 0;
    private int contentsScroll = 0;
    private int accountScroll = 0;
    private int adminScroll = 0;
    private int modalRenderableStart = 0;
    private int modalChildStart = 0;
    private int searchRefreshDelay = 0;
    private boolean modSearchRebuildPending = false;
    private boolean refocusHeaderSearch = false;
    private boolean refocusModSearch = false;
    private String hoveredCreateHelpTitleKey = "";
    private String hoveredCreateHelpBodyKey = "";

    public AuctionHouseScreen(AuctionSnapshotPayload payload) {
        super(Component.translatable("Auction House"));
        this.payload = payload;
    }

    private int liveTicks;
    private AuctionSnapshotPayload received;

    public void receive(net.austizz.ultimate_auction_system.network.MarketReportPayload report) {
        if (tools != null && marketRequest == report.request() && modal == Modal.MARKET) tools.receive(report.data());
    }

    private int toolsWidth() { return panelWidth < 510 ? 22 : Math.min(108, panelWidth / 6); }

    private void openTools() {
        marketReturn = modal;
        modal = Modal.MARKET;
        tools = new MarketPanel(this, font, payload.rules(), marketReturn == Modal.BIDS ? selectedAuction : null,
                marketReturn == Modal.CREATE || marketReturn == Modal.RELIST);
        rebuildWidgets();
        tools.request("VIEW", null);
    }

    void requestTools(String action, UUID id, String amount) {
        boolean details = marketReturn == Modal.BIDS || marketReturn == Modal.RELIST;
        int slot = marketReturn == Modal.CREATE && !createSelectionIsBundle() ? selectedInventorySlot : -1;
        MarketRequestPayload.Draft draft = action.equals("TEMPLATE") ? new MarketRequestPayload.Draft(
                bundleTitleDraft, startingBidDraft, buyoutDraft, reserveDraft, sealedBidDraft,
                (int) Math.ceil(selectedAuctionDuration().toSeconds() / 60d), descriptionDraft) : null;
        PacketDistributor.sendToServer(new MarketRequestPayload(++marketRequest, action,
                details && selectedAuction != null ? selectedAuction.auctionId() : null, id, slot,
                selectedAccountIdForAction(), amount, draft));
    }

    void applyListing(String opening, String buyout, net.minecraft.nbt.CompoundTag template) {
        startingBidDraft = opening;
        buyoutDraft = buyout;
        startingBidBox = buyoutBox = null;
        if (template != null) {
            bundleTitleDraft = template.getString("name");
            descriptionDraft = template.getString("description");
            reserveDraft = template.getString("reserve");
            sealedBidDraft = template.getString("format").equals("SEALED");
            reserveBox = null;
            bundleTitleBox = null;
            descriptionBox = null;
            LocalDateTime end = LocalDateTime.now().plusMinutes(Math.clamp(template.getInt("minutes"),
                    Math.min(payload.rules().minMinutes() + 1, payload.rules().maxHours() * 60), payload.rules().maxHours() * 60));
            selectedEndDate = end.toLocalDate();
            selectedEndHour = end.getHour();
            selectedEndMinute = end.getMinute();
        }
        closeModal();
    }

    void addToolField(AuctionEditBox field) { addRenderableWidget(field); }
    String toolAccount() { return bidAccountLabel() + "  " + selectedAccount().balance(); }
    boolean canFundTools() { return selectedAccount().present() && !selectedAccount().frozen(); }

    public void receive(net.austizz.ultimate_auction_system.network.AuctionDelta delta) {
        received = delta.apply(received == null ? payload : received);
        if (!delta.live() || liveReady()) refresh(received);
    }

    private boolean liveReady() {
        return !bidReviewPending && searchRefreshDelay == 0 && !isDragging()
                && (modal == Modal.NONE || modal == Modal.BIDS || modal == Modal.CONTENTS
                    || modal == Modal.BID || modal == Modal.BUYOUT || modal == Modal.CANCEL_LISTING)
                && !(getFocused() instanceof EditBox) && !(getFocused() instanceof AuctionTextArea);
    }

    @Override public void removed() {
        if (minecraft != null && minecraft.getConnection() != null) PacketDistributor.sendToServer(AuctionActionPayload.signal("CLOSE"));
        super.removed();
    }

    public void refresh(AuctionSnapshotPayload updated) {
        received = null;
        bidDraft = sanitizeMoneyInput(value(bidBox, bidDraft));
        UUID selectedAuctionId = selectedAuction == null ? null : selectedAuction.auctionId();
        UUID previousAccount = selectedAccountId;
        AuctionEntrySummary previous = selectedAuction;
        this.payload = updated;
        cachedDashboard = null;
        cachedBidEntry = null;
        cachedBids = null;
        if (selectedAuctionId != null) {
            selectedAuction = findAuction(updated, selectedAuctionId);
            Modal target = modal == Modal.ACCOUNT_SELECTOR ? accountSelectorReturnModal
                    : modal == Modal.DATE_PICKER ? datePickerReturnModal : modal;
            if (requiresListing(target)) {
                if (selectedAuction == null) modal = Modal.NONE;
                else if (target == Modal.BUYOUT && (!selectedAuction.canBuyout()
                        || !selectedAuction.buyoutPrice().equals(previous.buyoutPrice()))
                        || target == Modal.CANCEL_LISTING && !selectedAuction.canCancel()
                        || target == Modal.BID && !selectedAuction.canBid()) modal = Modal.BIDS;
            }
        }
        ensureSelectedAccount();
        if (!java.util.Objects.equals(previousAccount, selectedAccountId)) {
            resetBidReview();
            if (modal == Modal.BUYOUT) modal = Modal.BIDS;
        }
        if (modal == Modal.BID && bidReviewPending && bidReviewMatchesCurrent() && updated.success()) {
            bidReviewPending = false;
            bidReviewFresh = true;
        } else if (bidReviewPending || !updated.success()) resetBidReview();
        if (modal == Modal.ACCOUNT_SELECTOR && accountSelectorReturnModal == Modal.CONFIRM_CREATE
                && !updated.pendingListing().present()) modal = Modal.NONE;
        if (modal == Modal.ADMIN_PLAYER && selectedAdminPlayer() == null) modal = Modal.NONE;
        if (updated.pendingListing().present() && (modal == Modal.NONE || modal == Modal.CREATE || modal == Modal.CONFIRM_CREATE)) {
            if (modal != Modal.CONFIRM_CREATE) confirmationScroll = 0;
            modal = Modal.CONFIRM_CREATE;
        } else if (!updated.pendingListing().present() && modal == Modal.CONFIRM_CREATE) {
            modal = Modal.NONE;
        }
        rebuildWidgets();
    }

    public void openAuctionDetails(UUID auctionId) {
        if (auctionId == null) return;
        AuctionEntrySummary entry = findAuction(payload, auctionId);
        if (entry != null) {
            openBids(entry);
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        ensureSelectedAccount();
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (modal == Modal.MARKET) tools.tick();
        if (received != null && liveReady()) refresh(received);
        if (!payload.adminMode() && ++liveTicks >= 20) {
            liveTicks = 0;
            if (liveReady()) PacketDistributor.sendToServer(AuctionActionPayload.signal("LIVE"));
        }
        if (modal == Modal.DATE_PICKER && applyDate != null) updateDateButton();
        if (searchRefreshDelay > 0) {
            searchRefreshDelay--;
            if (searchRefreshDelay == 0) {
                refreshFromServer();
            }
        }
        if (updateAdminSearch) {
            updateAdminSearch = false;
            if (payload.adminMode() && adminSection == AdminSection.PLAYERS && modal == Modal.NONE) {
                int cursor = adminSearchBox.getCursorPosition();
                rebuildWidgets();
                setFocused(adminSearchBox);
                adminSearchBox.moveCursorTo(cursor, false);
            }
        }
        if (updatePersonal) {
            updatePersonal = false;
            if (modal == Modal.NONE && personalTab()) {
                int cursor = personalBox.getCursorPosition();
                rebuildWidgets();
                setFocused(personalBox);
                personalBox.moveCursorTo(cursor, false);
            }
        }
        if (modSearchRebuildPending) {
            modSearchRebuildPending = false;
            refocusModSearch = true;
            rebuildWidgets();
        }
    }

    @Override
    protected void rebuildWidgets() {
        searchDraft = value(searchBox, searchDraft);
        minPriceDraft = sanitizeMoneyInput(value(minPriceBox, minPriceDraft));
        maxPriceDraft = sanitizeMoneyInput(value(maxPriceBox, maxPriceDraft));
        bidDraft = sanitizeMoneyInput(value(bidBox, bidDraft));
        startingBidDraft = sanitizeMoneyInput(value(startingBidBox, startingBidDraft));
        buyoutDraft = sanitizeMoneyInput(value(buyoutBox, buyoutDraft));
        reserveDraft = sanitizeMoneyInput(value(reserveBox, reserveDraft));
        bundleTitleDraft = value(bundleTitleBox, bundleTitleDraft);
        descriptionDraft = value(descriptionBox, descriptionDraft);
        savedSearchNameDraft = value(savedSearchNameBox, savedSearchNameDraft);
        adminSearchDraft = value(adminSearchBox, adminSearchDraft);
        adminBannedEntryDraft = value(adminBannedEntryBox, adminBannedEntryDraft);
        adminBanReasonDraft = value(adminBanReasonBox, adminBanReasonDraft);
        adminBanExpiryDraft = value(adminBanExpiryBox, adminBanExpiryDraft);
        scrollBar = null;
        scrollingWidgets.clear();
        clearWidgets();
        panelWidth = Math.min(1000, width - (width < 400 ? 8 : 22));
        panelHeight = Math.min(700, height - (height < 300 ? 8 : 22));
        panelLeft = (width - panelWidth) / 2;
        panelTop = (height - panelHeight) / 2;

        if (payload.adminMode()) {
            rebuildAdminWidgets();
            return;
        }

        market = MarketLayout.fit(width, height, listView);
        panelLeft = market.left();
        panelTop = market.top();
        panelWidth = market.width();
        panelHeight = market.height();
        contentLeft = market.x();
        contentTop = market.cardsY();
        contentWidth = market.span();
        contentHeight = market.footerY() - contentTop;
        addMarketHeader();
        addMarketListings();

        modalRenderableStart = renderables.size();
        modalChildStart = children().size();
        if (modal != Modal.NONE) {
            clearFocus();
            clampModalScrolls();
            addModalWidgets();
            if (refocusModSearch && modal == Modal.MOD_FILTER && modSearchBox != null) {
                setFocused(modSearchBox);
                modSearchBox.setFocused(true);
            }
            refocusHeaderSearch = false;
            refocusModSearch = false;
        } else {
            refocusHeaderSearch = false;
        }
    }

    private void addMarketHeader() {
        int x = market.x(), right = market.right();
        int y = market.navY() - 25;
        boolean narrow = panelWidth < 450;
        int closeW = narrow ? 20 : 58;
        addAuctionButton(right - closeW, y, closeW, 20, "Close", AuctionButton.Style.GRAY, button -> onClose()).icon(Icon.CLOSE, narrow);
        int mailW = narrow ? 22 : Math.min(115, panelWidth / 5);
        addAuctionButton(right - closeW - 11 - mailW - toolsWidth(), y, toolsWidth(), 20, "Market tools",
                AuctionButton.Style.GRAY, b -> openTools()).icon(Icon.COIN, toolsWidth() == 22);
        Component delivery = Component.translatable("Deliveries").append(labelCount(payload.deliveries().size()));
        addAuctionButton(right - closeW - 6 - mailW, y, mailW, 20, delivery, AuctionButton.Style.GRAY, button -> {
            deliveryScroll = 0;
            modal = Modal.DELIVERY;
            rebuildWidgets();
        }).icon(Icon.MAIL, narrow);

        int createW = narrow ? 24 : Math.min(132, panelWidth / 4 - 9);
        addAuctionButton(right - createW, market.navY(), createW, 21, "Create Auction", AuctionButton.Style.GREEN, button -> {
            modal = Modal.PICK_ITEMS;
            createScroll = 0;
            resetCreateForm();
            rebuildWidgets();
        }).icon(Icon.PLUS, narrow);
        Tab[] tabs = {Tab.BROWSE, Tab.MY_BIDS, Tab.MY_AUCTIONS, Tab.DASHBOARD};
        int tabSpace = contentWidth - createW - 7;
        for (int i = 0; i < tabs.length; i++) {
            Tab tab = tabs[i];
            int a = i * tabSpace / 4, b = (i + 1) * tabSpace / 4;
            AuctionButton button = addAuctionButton(x + a, market.navY(), b - a - 2, 21, tab.label,
                    activeTab == tab ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.DARK, ignored -> {
                        activeTab = tab;
                        personalSearch = "";
                        personalFilter = 0;
                        marketPage = 0;
                        rebuildWidgets();
                    });
            button.active = activeTab != tab;
        }

        int tools = market.toolsY();
        addAuctionButton(right - 21, tools, 21, 20, "Refresh", AuctionButton.Style.GRAY, b -> refreshFromServer()).icon(Icon.REFRESH, true);
        addAuctionButton(right - 46, tools, 21, 20, listView ? "Grid view" : "List view", AuctionButton.Style.DARK, b -> {
            int first = marketPage * market.capacity();
            listView = !listView;
            marketPage = first / MarketLayout.fit(width, height, listView).capacity();
            rebuildWidgets();
        }).icon(listView ? Icon.GRID : Icon.LIST, true);

        if (activeTab == Tab.DASHBOARD) {
            List<DashboardSection> sections = dashboardSections();
            for (int i = 0; i < sections.size(); i++) {
                int index = i;
                int a = i * (contentWidth - 48) / sections.size();
                int b = (i + 1) * (contentWidth - 48) / sections.size();
                DashboardSection section = sections.get(i);
                Component label = Component.translatable(section.title()).append(" " + section.entries().size());
                addAuctionButton(x + a, tools, b - a - 3, 20, label,
                        dashboardIndex == i ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.DARK, btn -> {
                            dashboardIndex = index;
                            marketPage = 0;
                            rebuildWidgets();
                        });
            }
            return;
        }

        if (personalTab()) {
            int filterWidth = Math.min(115, contentWidth / 3);
            personalBox = new AuctionEditBox(font, x, tools, contentWidth - 56 - filterWidth, 20, Component.translatable("Search")).search();
            personalBox.setHint(Component.translatable(narrow ? "Search" : "Search items or sellers"));
            personalBox.setValue(personalSearch);
            personalBox.setResponder(text -> {
                personalSearch = text;
                marketPage = 0;
                updatePersonal = true;
            });
            addRenderableWidget(personalBox);
            String[] options = {"All", "Active", "Claimable", "History"};
            addAuctionButton(right - 51 - filterWidth, tools, filterWidth, 20, options[personalFilter],
                    personalFilter == 0 ? AuctionButton.Style.DARK : AuctionButton.Style.TAB_ACTIVE, b -> {
                        personalFilter = (personalFilter + 1) % options.length;
                        marketPage = 0;
                        rebuildWidgets();
                    });
            return;
        }

        int filterW = narrow ? 22 : 74;
        int sortW = narrow ? 84 : Math.min(132, contentWidth / 4);
        int sortX = right - 51 - sortW;
        int filterX = sortX - 5 - filterW;
        addAuctionButton(filterX, tools, filterW, 20, "Filters", filtersActive() ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.GRAY, button -> {
            modal = Modal.FILTER;
            filterScroll = 0;
            rebuildWidgets();
        }).icon(Icon.FILTER, narrow);
        addAuctionButton(sortX, tools, sortW, 20, sort.label(), AuctionButton.Style.DARK, button -> {
            AuctionSort[] options = AuctionSort.values();
            sort = options[(sort.ordinal() + 1) % options.length];
            marketPage = 0;
            rebuildWidgets();
            refreshFromServer();
        });

        searchBox = new AuctionEditBox(font, x, tools, filterX - x - 5, 20, Component.translatable("Search")).search();
        searchBox.setHint(Component.translatable(narrow ? "Search" : "Search items or sellers"));
        searchBox.setValue(searchDraft);
        searchBox.setResponder(value -> {
            searchDraft = value;
            marketPage = 0;
            refocusHeaderSearch = true;
            scheduleSearchRefresh();
        });
        addRenderableWidget(searchBox);
        if (refocusHeaderSearch && modal == Modal.NONE) setFocused(searchBox);
    }

    private boolean personalTab() {
        return activeTab == Tab.MY_BIDS || activeTab == Tab.MY_AUCTIONS;
    }

    private static String searchText(String value) {
        return ACCENTS.matcher(Normalizer.normalize(value, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private List<AuctionEntrySummary> personalListings(List<AuctionEntrySummary> entries) {
        String query = searchText(personalSearch.strip());
        if (personalFilter == 0 && query.isEmpty()) return entries;
        return entries.stream().filter(entry -> switch (personalFilter) {
            case 1 -> "ACTIVE".equals(normalizedState(entry));
            case 2 -> entry.canClaim();
            case 3 -> !"ACTIVE".equals(normalizedState(entry));
            default -> true;
        }).filter(entry -> query.isEmpty() || searchText(entry.itemName()).contains(query)
                || searchText(entry.sellerName()).contains(query)).toList();
    }

    private void changeMarketPage(int amount) {
        int next = clamp(marketPage + amount, 0, pageCount - 1);
        if (next == marketPage) return;
        marketPage = next;
        rebuildWidgets();
    }

    private void addMarketListings() {
        List<AuctionEntrySummary> entries = visibleEntries();
        pageCount = market.pages(entries.size());
        marketPage = clamp(marketPage, 0, pageCount - 1);
        int start = marketPage * market.capacity();
        int end = Math.min(start + market.capacity(), entries.size());
        cards.clear();
        for (int i = start; i < end; i++) {
            AuctionEntrySummary entry = entries.get(i);
            MarketLayout.Cell cell = market.cell(i - start);
            boolean watched = entry.viewerReceivesNotifications();
            addAuctionButton(cell.watchX(), cell.watchY(), 18, 18, watched ? "Watching" : "Notify",
                    AuctionButton.Style.GRAY, b -> sendAuctionAction("TOGGLE_NOTIFICATIONS", entry, "", null))
                    .icon(watched ? Icon.SAVED : Icon.STAR, true);
            boolean bid = entry.canBid() && activeTab != Tab.MY_AUCTIONS;
            boolean claim = entry.canClaim() && !isClaimed(entry) && !canRelist(entry);
            String action = bid ? bidActionLabel(entry) : claim ? "Claim" : "Details";
            if (bid && font.width(Component.translatable(action).withStyle(ChatFormatting.BOLD)) > cell.actionW() - 6) {
                action = entry.viewerHasBid() ? "Raise" : "Bid";
            }
            addAuctionButton(cell.actionX(), cell.actionY(), cell.actionW(), 20, action,
                    claim || bid ? AuctionButton.Style.GREEN : AuctionButton.Style.GRAY, b -> {
                        if (bid) openBid(entry);
                        else if (claim) sendAuctionAction("CLAIM", entry, "", null);
                        else openBids(entry);
                    });
            AbstractButton details = addInvisibleButton(cell.x(), cell.y(), cell.width(), cell.height(),
                    Component.translatable("Auction details").append(" - " + entry.itemName()), b -> openBids(entry));
            cards.add(new MarketCard(font, entry, cell, details, rarityColor(entry.rarity()), currentBidText(entry)));
        }
        int right = market.right(), y = market.footerY();
        addAuctionButton(right - 96, y, 20, 18, "Previous page", AuctionButton.Style.DARK, b -> changeMarketPage(-1))
                .icon(Icon.PREV, true).active = marketPage > 0;
        addAuctionButton(right - 20, y, 20, 18, "Next", AuctionButton.Style.DARK, b -> changeMarketPage(1))
                .icon(Icon.NEXT, true).active = marketPage + 1 < pageCount;
        marketCount = entries.size();
    }

    private void rebuildAdminWidgets() {
        adminLayout = new AdminLayout(panelWidth, panelHeight, AdminSection.values().length);
        contentLeft = panelLeft + panelWidth - 14 - adminLayout.contentWidth();
        contentTop = panelTop + adminLayout.contentTop() + (payload.message().isBlank() ? 0 : 14);
        contentWidth = adminLayout.contentWidth();
        contentHeight = panelTop + panelHeight - contentTop - 14;

        boolean compact = panelWidth < 430;
        int closeW = compact ? 20 : 58;
        int refreshW = compact ? 20 : 80;
        int closeX = panelLeft + panelWidth - closeW - 14;
        addAuctionButton(closeX, panelTop + 12, closeW, 21, "Close", AuctionButton.Style.GRAY, button -> onClose()).icon(Icon.CLOSE, compact);
        addAuctionButton(closeX - refreshW - 5, panelTop + 12, refreshW, 21, "Refresh", AuctionButton.Style.GRAY, button -> refreshFromServer()).icon(Icon.REFRESH, compact);

        for (AdminSection section : AdminSection.values()) {
            var cell = adminLayout.nav(section.ordinal());
            addAdminSectionButton(panelLeft + cell.x(), panelTop + cell.y(), cell.width(), cell.height(), section);
        }
        clampAdminScroll();
        if (adminSection == AdminSection.AUCTIONS || adminSection == AdminSection.MODERATION) {
            clampAuctionScroll();
            addContentButtons();
        } else if (adminSection == AdminSection.PLAYERS) {
            addAdminPlayerWidgets();
        } else if (adminSection == AdminSection.BANNED_ITEMS) {
            addAdminBannedEntryWidgets();
        } else if (adminSection == AdminSection.SUSPICION) {
            addAdminSuspicionWidgets();
        } else if (adminSection == AdminSection.RECOVERY) {
            addAdminRecoveryWidgets();
        }

        modalRenderableStart = renderables.size();
        modalChildStart = children().size();
        if (modal != Modal.NONE) {
            clearFocus();
            clampModalScrolls();
            addModalWidgets();
            refocusHeaderSearch = false;
            refocusModSearch = false;
        }
    }

    private void addAdminSectionButton(int x, int y, int w, int h, AdminSection section) {
        AuctionButton button = addAuctionButton(x, y, w, h, section.label, adminSection == section ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.DARK, ignored -> {
            adminSection = section;
            adminScroll = 0;
            auctionScroll = 0;
            modal = Modal.NONE;
            rebuildWidgets();
        });
        button.active = adminSection != section;
    }

    AuctionButton addAuctionButton(int x, int y, int w, int h, String label, AuctionButton.Style style, Consumer<AuctionButton> onPress) {
        return addRenderableWidget(new AuctionButton(x, y, w, h, Component.translatable(label), style, onPress));
    }

    AuctionButton addAuctionButton(int x, int y, int w, int h, Component label, AuctionButton.Style style, Consumer<AuctionButton> onPress) {
        return addRenderableWidget(new AuctionButton(x, y, w, h, label, style, onPress));
    }

    private AbstractButton addInvisibleButton(int x, int y, int w, int h, Component label, Consumer<AbstractButton> onPress) {
        AbstractButton button = new AbstractButton(x, y, w, h, label) {
            @Override
            public void onPress() {
                if (onPress != null) {
                    onPress.accept(this);
                }
            }

            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            }

            @Override
            protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
                defaultButtonNarrationText(narrationElementOutput);
            }
        };
        return addRenderableWidget(button);
    }

    private void addContentButtons() {
        List<AuctionEntrySummary> entries = visibleEntries();
        int rowHeight = auctionRowHeight();
        int listTop = auctionListTop();
        int listBottom = auctionListBottom();
        int start = Math.max(0, auctionScroll / rowHeight);
        int visibleRows = Math.max(1, auctionListViewportHeight() / rowHeight);
        int end = Math.min(entries.size(), start + visibleRows + 2);

        for (int i = start; i < end; i++) {
            AuctionEntrySummary entry = entries.get(i);
            int rowTop = listTop + i * rowHeight - auctionScroll;
            if (rowTop + rowHeight < listTop || rowTop > listBottom) {
                continue;
            }
            addRowActionButtons(entry, rowTop, rowHeight);
        }
    }

    private void addRowActionButtons(AuctionEntrySummary entry, int rowTop, int rowHeight) {
        List<RowAction> actions = new ArrayList<>();
        actions.add(new RowAction("Inspect", AuctionButton.Style.GRAY, button -> openBids(entry)));
        if ("FAILED_SETTLEMENT".equals(normalizedState(entry))) {
            actions.add(new RowAction("Retry Pay", AuctionButton.Style.GREEN, button -> sendAdminAuctionAction("ADMIN_RETRY_SETTLEMENT", entry)));
        }
        if (adminCanForceCancel(entry)) {
            actions.add(new RowAction("Force Cancel", AuctionButton.Style.RED, button -> openAdminForceCancel(entry)));
        }
        addRowButtons(actions, rowTop);
    }

    private void addRowButtons(List<RowAction> actions, int rowTop) {
        int buttonH = 20;
        int gap = 6;
        int buttonW = 86;
        int totalW = actions.size() * buttonW + Math.max(0, actions.size() - 1) * gap;
        if (!compactAdminRows() && contentWidth >= 760 && totalW <= contentWidth - 260) {
            int x = contentLeft + contentWidth - totalW - 14;
            int y = rowTop + auctionRowHeight() - 44;
            for (RowAction action : actions) {
                AuctionButton button = addAuctionButton(x, y, buttonW, buttonH, action.label(), action.style(), action.onPress());
                button.active = action.active();
                setVisibleInAuctionList(button);
                x += buttonW + gap;
            }
            return;
        }

        int stackedButtonW = 88;
        int x = contentLeft + contentWidth - stackedButtonW - 14;
        int y = rowTop + (auctionRowHeight() - 8 - actions.size() * (buttonH + 3) + 3) / 2;
        for (RowAction action : actions) {
            AuctionButton button = addAuctionButton(x, y, stackedButtonW, buttonH, action.label(), action.style(), action.onPress());
            button.active = action.active();
            setVisibleInAuctionList(button);
            y += buttonH + 3;
        }
    }

    private void addModalWidgets() {
        int modalW = modalWidth();
        int modalH = modalHeight();
        int x = modalX(modalW);
        int y = modalY(modalH);
        int closeY = y + modalH - 33;

        addAuctionButton(x + modalW - 30, y + 8, 20, 20, "Close", AuctionButton.Style.GRAY, button -> closeModal()).icon(Icon.CLOSE, true);

        if (modal == Modal.BIDS || modal == Modal.CREATE || modal == Modal.RELIST) {
            int tw = modalW < 375 ? 21 : 92;
            addAuctionButton(x + modalW - (modal == Modal.CREATE ? 78 : 35) - tw, y + 8, tw, 20, "Market tools",
                    AuctionButton.Style.GRAY, b -> openTools()).icon(Icon.COIN, tw == 21);
        }
        if (modal == Modal.MARKET) {
            tools.widgets(x, y, modalW, modalH);
        } else if (modal == Modal.ADMIN_PLAYER) {
            addPlayerControls(x, y, modalW, modalH);
        } else if (modal == Modal.BID) {
            addBidModalWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.BUYOUT || modal == Modal.CANCEL_LISTING) {
            addReviewActions(x, y, modalW, modalH);
        } else if (modal == Modal.PICK_ITEMS) {
            addPickerWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.CREATE || modal == Modal.RELIST) {
            addListingWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.CONFIRM_CREATE) {
            addConfirmCreateModalWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.DATE_PICKER) {
            addDatePickerWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.DELIVERY) {
            int rowY = modalBodyTop(y) + 4 - deliveryScroll;
            for (AuctionDeliverySummary delivery : payload.deliveries()) {
                if (rowY + 22 > modalBodyTop(y) && rowY < modalBodyBottom(y, modalH)) {
                    AuctionButton button = addAuctionButton(x + modalW - 104, rowY, 84, 22, "Withdraw", AuctionButton.Style.GREEN,
                            b -> sendAuctionAction("WITHDRAW_DELIVERY", null, "", delivery.deliveryId()));
                    setVisibleInModalBody(button, modalBodyTop(y), modalBodyBottom(y, modalH));
                }
                rowY += 34;
            }
            addAuctionButton(x + modalW - 86, closeY, 70, 22, "Close", AuctionButton.Style.GRAY, button -> closeModal());
        } else if (modal == Modal.BIDS) {
            addDetailActions(x, y, modalW, modalH);
        } else if (modal == Modal.FILTER) {
            addFilterModalWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.MOD_FILTER) {
            addModFilterModalWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.CONTENTS) {
            addAuctionButton(x + modalW - 100, closeY, 80, 24, "Back", AuctionButton.Style.GRAY, button -> closeModal());
        } else if (modal == Modal.ACCOUNT_SELECTOR) {
            addAccountSelectorModalWidgets(x, y, modalW, modalH);
        } else if (modal == Modal.ADMIN_FORCE_CANCEL) {
            addAdminForceCancelModalWidgets(x, y, modalW, modalH);
        }
    }

    private void addAccountSelectorModalWidgets(int x, int y, int modalW, int modalH) {
        int listTop = modalBodyTop(y);
        int listBottom = modalBodyBottom(y, modalH);
        int rowH = 52;
        int rowY = listTop + 4 - accountScroll;
        for (AuctionAccountSummary account : accountOptions()) {
            int top = Math.max(listTop + 2, rowY);
            int bottom = Math.min(listBottom - 2, rowY + rowH - 4);
            if (!account.frozen() && bottom > top) {
                addInvisibleButton(x + 24, top, modalW - 48, bottom - top,
                        Component.literal(accountSelectorRowTitle(account)), ignored -> chooseAccount(account));
            }
            rowY += rowH;
        }
        addAuctionButton(x + 20, y + modalH - 38, Math.max(96, modalW / 3), 26, "Cancel", AuctionButton.Style.GRAY, button -> closeModal());
    }

    private void addAdminForceCancelModalWidgets(int x, int y, int modalW, int modalH) {
        int reasonY = y + 107;
        adminForceCancelReasonBox = new AuctionEditBox(font, x + 20, reasonY, modalW - 40, 24, Component.translatable("Force-Cancel Reason"));
        adminForceCancelReasonBox.setHint(Component.translatable("Required admin reason"));
        adminForceCancelReasonBox.setValue(adminForceCancelReasonDraft);
        addRenderableWidget(adminForceCancelReasonBox);

        int actionY = y + modalH - 38;
        int actionW = (modalW - 56) / 3;
        addAuctionButton(x + 20, actionY, actionW, 26, "Cancel", AuctionButton.Style.GRAY, button -> closeModal());
        AuctionButton sendBack = addAuctionButton(x + 28 + actionW, actionY, actionW, 26, "Return to Seller", AuctionButton.Style.GREEN, button -> sendAdminForceCancelAction(false));
        AuctionButton recover = addAuctionButton(x + modalW - actionW - 20, actionY, actionW, 26, "Move to Recovery", AuctionButton.Style.RED, button -> sendAdminForceCancelAction(true));
        sendBack.active = recover.active = !adminForceCancelReasonDraft.isBlank();
        adminForceCancelReasonBox.setResponder(value -> {
            adminForceCancelReasonDraft = value;
            sendBack.active = recover.active = !value.isBlank();
        });
    }

    private void addConfirmCreateModalWidgets(int x, int y, int modalW, int modalH) {
        addFeeControl(x, y, modalW, modalH);
        int actionY = y + modalH - 38;
        int actionW = Math.max(112, (modalW - 52) / 2);
        addAuctionButton(x + 20, actionY, actionW, 26, "Discard", AuctionButton.Style.GRAY, button -> sendAuctionAction("DISCARD_CREATE", null, "", null));
        AuctionButton confirm = addAuctionButton(x + modalW - actionW - 20, actionY, actionW, 26, "Confirm Auction", AuctionButton.Style.GREEN, button -> sendAuctionAction("CONFIRM_CREATE", null, "", null));
        confirm.active = payload.pendingListing().present();
    }

    private record BidLayout(int top, int account, int input, int quick, int actions, int controlH) {
        static BidLayout fit(int y, int h) {
            boolean small = h < 270;
            int extra = h - (small ? 228 : 270);
            int actions = y + h - (small ? 31 : 37);
            int quick = actions - (small ? 49 : 54);
            int field = quick - (small ? 24 : 30);
            return new BidLayout(y + (small ? 39 : 44), y + (small ? 79 : 99) + extra / 2,
                    field, quick, actions, small ? 19 : 23);
        }
    }

    private void addBidModalWidgets(int x, int y, int modalW, int modalH) {
        BidLayout layout = BidLayout.fit(y, modalH);
        int left = x + 14;
        int span = modalW - 28;
        int h = layout.controlH();
        bidBox = new AuctionEditBox(font, left, layout.input(), span - 54, h, Component.translatable("Bid Amount"));
        bidBox.setHint(Component.translatable("Bid Amount"));
        bidBox.setFilter(this::moneyInput);
        if (bidDraft.isBlank()) bidDraft = nextBidValue(selectedAuction);
        bidBox.setValue(bidDraft);
        addRenderableWidget(bidBox);
        addAuctionButton(left + span - 48, layout.input(), 48, h, "MIN", AuctionButton.Style.GRAY,
                b -> bidBox.setValue(nextBidValue(selectedAuction)));
        String[] steps = {"100", "500", "1000", "5000"};
        for (int i = 0; i < steps.length; i++) {
            int start = i * (span + 6) / 4, end = (i + 1) * (span + 6) / 4;
            String step = steps[i];
            addAuctionButton(left + start, layout.quick(), end - start - 6, h, Component.literal("+$" + step),
                    AuctionButton.Style.DARK, b -> addBidIncrement(step));
        }
        int accountH = layout.input() - 17 - layout.account();
        addAuctionButton(left + span - 66, layout.account() + (accountH - 18) / 2, 61, 18,
                "Change", AuctionButton.Style.GRAY, b -> openAccountSelector()).active = !accountOptions().isEmpty();
        int half = (span - 8) / 2;
        addAuctionButton(left, layout.actions(), half, h, "Cancel", AuctionButton.Style.GRAY, b -> closeModal());
        AuctionButton submit = addAuctionButton(left + span - half, layout.actions(), half, h, "Review Bid",
                AuctionButton.Style.GREEN, b -> submitOrReviewBid());
        bidBox.setResponder(value -> {
            bidDraft = sanitizeMoneyInput(value);
            if (!bidReviewMatchesCurrent()) resetBidReview();
            updateBidButton(submit);
        });
        updateBidButton(submit);
    }

    private void updateBidButton(AuctionButton button) {
        if (bidBox instanceof AuctionEditBox box) box.invalid(invalidBid());
        button.setMessage(Component.translatable(bidReviewFresh ? "Confirm Bid" : "Review Bid"));
        button.active = !bidReviewPending && validBidAmount() && (!bidReviewFresh || bidSubmitAllowed());
    }

    private void addPickerWidgets(int x, int y, int w, int h) {
        inventoryGridLeft = x + 18;
        inventoryGridTop = y + 67;
        int half = (w - 36) / 2;
        addAuctionButton(x + 14, y + h - 34, half, 24, "Cancel", AuctionButton.Style.GRAY, b -> closeModal());
        addAuctionButton(x + w - 14 - half, y + h - 34, half, 24, "Continue", AuctionButton.Style.GREEN, b -> {
            modal = Modal.CREATE;
            createScroll = 0;
            rebuildWidgets();
        }).active = !selectedInventoryStacks().isEmpty();
    }

    private ListingFormLayout listingLayout(int x, int y, int w) {
        return ListingFormLayout.fit(x, y, w, createScroll, modal == Modal.CREATE && createSelectionIsBundle());
    }

    private AuctionEditBox priceField(ListingFormLayout layout, int column, String key, String hint, String draft,
                               Consumer<String> responder, int top, int bottom) {
        AuctionEditBox box = new AuctionEditBox(font, layout.priceX(column), layout.priceY(), layout.priceWidth(),
                ListingFormLayout.CONTROL, Component.translatable(key));
        Component placeholder = Component.translatable(hint);
        if (font.width(placeholder) > box.getInnerWidth()) {
            placeholder = Component.translatable(column == 0 ? "Opening" : "Optional");
        }
        box.setHint(placeholder);
        box.setFilter(this::moneyInput);
        box.setValue(draft);
        box.setResponder(value -> {
            responder.accept(value);
            checkListingPrices();
        });
        setVisibleInModalBody(box, top, bottom);
        return addRenderableWidget(box);
    }

    private void addListingWidgets(int x, int y, int w, int h) {
        ListingFormLayout form = listingLayout(x, y, w);
        int top = modalBodyTop(y), bottom = modalBodyBottom(y, h);
        if (form.bundle()) {
            bundleTitleBox = new AuctionEditBox(font, form.left(), form.titleY(), form.span(), 22, Component.translatable("Bundle Title"));
            bundleTitleBox.setHint(Component.literal(generatedSelectedBundleTitle()));
            bundleTitleBox.setValue(bundleTitleDraft);
            bundleTitleBox.setResponder(value -> bundleTitleDraft = value);
            setVisibleInModalBody(bundleTitleBox, top, bottom);
            addRenderableWidget(bundleTitleBox);
        }
        startingBidBox = priceField(form, 0, "Starting Bid", "Enter starting bid", startingBidDraft, value -> startingBidDraft = value, top, bottom);
        buyoutBox = priceField(form, 1, "Buyout", "Optional buyout", buyoutDraft, value -> buyoutDraft = value, top, bottom);
        reserveBox = priceField(form, 2, "Reserve", "Optional hidden reserve", reserveDraft, value -> reserveDraft = value, top, bottom);
        AuctionButton format = addAuctionButton(form.left(), form.optionsY(), form.half(), 22, Component.literal(form.narrow() ? auctionFormatLabel(sealedBidDraft) : sealedBidToggleLabel()),
                sealedBidDraft ? AuctionButton.Style.GREEN : AuctionButton.Style.GRAY, button -> {
                    sealedBidDraft = !sealedBidDraft;
                    rebuildWidgets();
                });
        setVisibleInModalBody(format, top, bottom);
        format.active &= payload.rules().sealed() || sealedBidDraft;
        reserveBox.active &= payload.rules().reserves() || !reserveDraft.isBlank();
        AuctionButton end = addAuctionButton(form.dateX(), form.optionsY(), form.half(), 22, Component.literal(endDateDisplay()),
                AuctionButton.Style.DARK, b -> {
                    datePickerReturnModal = modal;
                    endBeforePicker = selectedEndDateTime();
                    modal = Modal.DATE_PICKER;
                    calendarMonth = YearMonth.from(selectedEndDate);
                    rebuildWidgets();
                });
        setVisibleInModalBody(end, top, bottom);
        descriptionBox = new AuctionTextArea(font, form.left(), form.descriptionY(), form.span(), form.descriptionHeight(), Component.translatable("Description"));
        descriptionBox.setHint(Component.translatable("Describe the auction"));
        descriptionBox.setMaxLength(AuctionActionPayload.MAX_DESCRIPTION_LENGTH);
        descriptionBox.setValue(descriptionDraft);
        descriptionBox.setResponder(value -> descriptionDraft = value);
        setVisibleInModalBody(descriptionBox, top, bottom);
        addRenderableWidget(descriptionBox);
        addFeeControl(x, y, w, h);
        boolean relist = modal == Modal.RELIST;
        int half = (w - 40) / 2;
        addAuctionButton(form.left(), y + h - 34, half, 24, relist ? "Cancel" : "Back", AuctionButton.Style.GRAY, b -> closeModal());
        listingSubmit = addAuctionButton(x + w - 16 - half, y + h - 34, half, 24, relist ? "Relist Auction" : "Create Auction",
                AuctionButton.Style.GREEN, b -> {
                    if (relist) sendRelistAction();
                    else sendCreateAction();
                });
        checkListingPrices();
    }

    private void checkListingPrices() {
        BigDecimal start = moneyDraft(startingBidDraft);
        BigDecimal buyout = moneyDraft(buyoutDraft);
        BigDecimal reserve = moneyDraft(reserveDraft);
        boolean lowReserve = reserve.signum() > 0 && reserve.compareTo(start) < 0;
        boolean lowBuyout = buyout.signum() > 0 && buyout.compareTo(start) < 0;
        boolean belowReserve = buyout.signum() > 0 && buyout.compareTo(reserve) < 0;
        boolean fractionalStart = start.stripTrailingZeros().scale() > 0;
        boolean fractionalBuyout = buyout.stripTrailingZeros().scale() > 0;
        boolean fractionalReserve = reserve.stripTrailingZeros().scale() > 0;
        startingBidBox.invalid(fractionalStart);
        buyoutBox.invalid(fractionalBuyout || lowBuyout || belowReserve);
        reserveBox.invalid(fractionalReserve || lowReserve);
        priceError = !payload.rules().reserves() && reserve.signum() > 0 ? "Reserve-price auctions are disabled on this server."
                : !payload.rules().sealed() && sealedBidDraft ? "Sealed-bid auctions are disabled on this server."
                : !validDuration() ? "Check auction duration"
                : fractionalStart || fractionalBuyout || fractionalReserve ? "Prices must use whole dollars."
                : lowReserve ? "Reserve price must be at least the starting bid."
                : lowBuyout ? "Buyout price must be at least the starting bid."
                : belowReserve ? "Buyout price must be at least the reserve price." : null;
        listingSubmit.active = priceError == null && (modal == Modal.RELIST ? selectedAuction != null : !selectedInventoryStacks().isEmpty());
    }

    private void addFeeControl(int x, int y, int w, int h) {
        addAuctionButton(x + w - 96, y + h - 73, 74, 20, "Change", AuctionButton.Style.GRAY,
                b -> openAccountSelector()).active = !accountOptions().isEmpty();
    }

    private void addFilterModalWidgets(int x, int y, int modalW, int modalH) {
        int bodyTop = modalBodyTop(y);
        int bodyBottom = modalBodyBottom(y, modalH);
        int scroll = filterScroll;
        int fieldX = x + 18;
        int fieldW = modalW - 36;
        int half = (fieldW - 8) / 2;
        int second = fieldX + half + 8;

        AuctionButton categoryButton = addAuctionButton(fieldX, y + 62 - scroll, half, 22, category.label(), AuctionButton.Style.GRAY, button -> {
            AuctionCategory[] values = AuctionCategory.values();
            category = values[(category.ordinal() + 1) % values.length];
            auctionScroll = 0;
            rebuildWidgets();
        });
        setVisibleInModalBody(categoryButton, bodyTop, bodyBottom);

        AuctionButton modButton = addAuctionButton(second, y + 62 - scroll, half, 22, selectedModLabel(), !selectedModId.isBlank() ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.GRAY, button -> {
            pendingModId = selectedModId;
            modSearchDraft = "";
            modScroll = 0;
            modal = Modal.MOD_FILTER;
            rebuildWidgets();
        });
        setVisibleInModalBody(modButton, bodyTop, bodyBottom);

        minPriceBox = new AuctionEditBox(font, fieldX, y + 104 - scroll, half, 20, Component.translatable("Min Price"));

        minPriceBox.setFilter(this::moneyInput);
        minPriceBox.setValue(minPriceDraft);
        minPriceBox.setResponder(value -> minPriceDraft = value);
        setVisibleInModalBody(minPriceBox, bodyTop, bodyBottom);
        addRenderableWidget(minPriceBox);

        maxPriceBox = new AuctionEditBox(font, second, y + 104 - scroll, half, 20, Component.translatable("Max Price"));

        maxPriceBox.setFilter(this::moneyInput);
        maxPriceBox.setValue(maxPriceDraft);
        maxPriceBox.setResponder(value -> maxPriceDraft = value);
        setVisibleInModalBody(maxPriceBox, bodyTop, bodyBottom);
        addRenderableWidget(maxPriceBox);

        AuctionButton timeButton = addAuctionButton(fieldX, y + 146 - scroll, half, 22, timeFilterLabel(), AuctionButton.Style.GRAY, button -> {
            if (maxHoursLeft == 0L) {
                maxHoursLeft = 1L;
            } else if (maxHoursLeft == 1L) {
                maxHoursLeft = 24L;
            } else if (maxHoursLeft == 24L) {
                maxHoursLeft = 168L;
            } else {
                maxHoursLeft = 0L;
            }
            auctionScroll = 0;
            rebuildWidgets();
        });
        setVisibleInModalBody(timeButton, bodyTop, bodyBottom);

        AuctionButton sortButton = addAuctionButton(second, y + 146 - scroll, half, 22, sort.label(), AuctionButton.Style.GRAY, button -> {
            AuctionSort[] values = AuctionSort.values();
            sort = values[(sort.ordinal() + 1) % values.length];
            auctionScroll = 0;
            rebuildWidgets();
        });
        setVisibleInModalBody(sortButton, bodyTop, bodyBottom);

        savedSearchNameBox = new AuctionEditBox(font, fieldX, y + 192 - scroll, Math.max(80, fieldW - 116), 20, Component.translatable("Saved Search Name"));
        savedSearchNameBox.setHint(Component.translatable("Name this search"));
        savedSearchNameBox.setValue(savedSearchNameDraft);
        savedSearchNameBox.setResponder(value -> savedSearchNameDraft = value);
        setVisibleInModalBody(savedSearchNameBox, bodyTop, bodyBottom);
        addRenderableWidget(savedSearchNameBox);

        AuctionButton saveSearchButton = addAuctionButton(fieldX + fieldW - 108, y + 192 - scroll, 108, 20, "Save Current", AuctionButton.Style.GREEN, button -> sendSavedSearchAction("SAVE_SEARCH", null));
        setVisibleInModalBody(saveSearchButton, bodyTop, bodyBottom);

        int rowY = y + 219 - scroll;
        int rowH = 56;
        for (AuctionSavedSearchPayload savedSearch : savedSearches()) {
            int buttonY = rowY + 32;
            int actionW = Math.max(54, Math.min(72, (fieldW - 16) / 4));
            AuctionButton runButton = addAuctionButton(fieldX + fieldW - actionW * 3 - 12, buttonY, actionW, 18, "Run", AuctionButton.Style.GREEN, button -> runSavedSearch(savedSearch));
            AuctionButton renameButton = addAuctionButton(fieldX + fieldW - actionW * 2 - 8, buttonY, actionW, 18, "Rename", AuctionButton.Style.GRAY, button -> sendSavedSearchAction("RENAME_SEARCH", savedSearch));
            AuctionButton deleteButton = addAuctionButton(fieldX + fieldW - actionW - 4, buttonY, actionW, 18, "Delete", AuctionButton.Style.RED, button -> sendSavedSearchAction("DELETE_SEARCH", savedSearch));
            setVisibleInModalBody(runButton, bodyTop, bodyBottom);
            setVisibleInModalBody(renameButton, bodyTop, bodyBottom);
            setVisibleInModalBody(deleteButton, bodyTop, bodyBottom);
            rowY += rowH;
        }

        addAuctionButton(x + 18, y + modalH - 36, modalW - 118, 26, "Apply Filters", AuctionButton.Style.GREEN, button -> applyFilters());
        addAuctionButton(x + modalW - 88, y + modalH - 36, 70, 26, "Reset filters", AuctionButton.Style.GRAY, button -> {
            category = AuctionCategory.ALL;
            sort = AuctionSort.ENDING_SOON;
            selectedModId = "";
            maxHoursLeft = 0;
            minPriceBox.setValue("");
            maxPriceBox.setValue("");
            applyFilters();
        });
    }

    private void addModFilterModalWidgets(int x, int y, int modalW, int modalH) {
        int listTop = y + 88;
        int listBottom = y + modalH - 52;
        int rowH = 32;

        modSearchBox = new AuctionEditBox(font, x + 18, y + 54, modalW - 36, 22, Component.translatable("Search Mods"));
        modSearchBox.setHint(Component.translatable("Search mods"));
        modSearchBox.setValue(modSearchDraft);
        modSearchBox.setResponder(value -> {
            modSearchDraft = value;
            modScroll = 0;
            refocusModSearch = true;
            modSearchRebuildPending = true;
        });
        addRenderableWidget(modSearchBox);

        List<ModOption> options = modOptions();
        int start = Math.max(0, modScroll / rowH);
        int visibleRows = Math.max(1, (listBottom - listTop) / rowH);
        int end = Math.min(options.size(), start + visibleRows + 1);
        for (int i = start; i < end; i++) {
            ModOption option = options.get(i);
            int rowY = listTop + i * rowH - modScroll;
            if (rowY + rowH < listTop || rowY > listBottom) {
                continue;
            }
            int buttonTop = Math.max(rowY, listTop);
            int buttonBottom = Math.min(rowY + rowH - 3, listBottom);
            if (buttonBottom <= buttonTop) {
                continue;
            }
            addInvisibleButton(x + 18, buttonTop, modalW - 36, buttonBottom - buttonTop, Component.literal(option.displayName()), button -> {
                pendingModId = option.modId();
                rebuildWidgets();
            });
        }

        addAuctionButton(x + 18, y + modalH - 36, 112, 26, "Cancel", AuctionButton.Style.GRAY, button -> {
            modal = Modal.FILTER;
            rebuildWidgets();
        });
        addAuctionButton(x + modalW - 130, y + modalH - 36, 112, 26, "Confirm", AuctionButton.Style.GREEN, button -> {
            selectedModId = pendingModId == null ? "" : pendingModId;
            auctionScroll = 0;
            modal = Modal.FILTER;
            rebuildWidgets();
        });
    }

    private void addPlayerControls(int x, int y, int w, int h) {
        var selected = selectedAdminPlayer();
        if (selected == null) return;
        int left = x + 12;
        int span = w - 24;
        int controls = y + h - 102;
        String[] labels = {"Create", "Bid", "Buyout", "Watch"};
        boolean[] blocked = {adminBlockCreate, adminBlockBid, adminBlockBuyout, adminBlockWatch};
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            int a = i * (span + 4) / 4, b = (i + 1) * (span + 4) / 4;
            addAuctionButton(left + a, controls, b - a - 4, 20, labels[i],
                    blocked[i] ? AuctionButton.Style.RED : AuctionButton.Style.GRAY, button -> {
                        blocked[index] = !blocked[index];
                        adminBlockCreate = blocked[0];
                        adminBlockBid = blocked[1];
                        adminBlockBuyout = blocked[2];
                        adminBlockWatch = blocked[3];
                        rebuildWidgets();
                    });
        }
        int half = (span - 6) / 2;
        adminBanReasonBox = new AuctionEditBox(font, left, controls + 41, half, 20, Component.translatable("Reason"));
        adminBanReasonBox.setValue(adminBanReasonDraft);
        adminBanReasonBox.setResponder(value -> adminBanReasonDraft = value);
        addRenderableWidget(adminBanReasonBox);
        adminBanExpiryBox = new AuctionEditBox(font, left + half + 6, controls + 41, half, 20, Component.translatable("Expires"));
        adminBanExpiryBox.setValue(adminBanExpiryDraft);
        adminBanExpiryBox.setResponder(value -> adminBanExpiryDraft = value);
        adminBanExpiryBox.setHint(Component.translatable("Expires: 2026-06-06T18:30 or blank"));
        addRenderableWidget(adminBanExpiryBox);
        addAuctionButton(left, controls + 70, half, 21, "Unban", AuctionButton.Style.GRAY,
                button -> sendAdminBanAction("REVOKE_BAN", selected)).active = selected.banActive();
        addAuctionButton(left + half + 6, controls + 70, half, 21, "Apply Ban", AuctionButton.Style.RED,
                button -> sendAdminBanAction("APPLY_BAN", selected));
    }

    private void renderPlayerDetails(GuiGraphics g, int x, int y, int w, int h) {
        var p = selectedAdminPlayer();
        if (p == null) return;
        int controls = y + h - 102;
        int left = x + 12;
        renderAdminCard(g, left, y + 38, w - 24, controls - y - 56);
        drawMetric(g, Component.translatable("Inspecting {0}", p.playerName()).withStyle(ChatFormatting.BOLD), left, y + 44, w - 24, GOLD);
        drawMetric(g, Component.translatable("Active {0}  Bids {1}  Sold {2}  Bought {3}", p.activeListings(), p.bidCount(), p.soldCount(), p.boughtCount()), left, y + 56, w - 24, TEXT);
        drawMetric(g, Component.translatable("Bid volume {0}  Sold value {1}", p.bidVolume(), p.soldValue()), left, y + 68, w - 24, TEXT);
        drawMetric(g, Component.translatable("Listing limit {0} / {1} active", p.activeListings(), p.maxActiveListings()), left, y + 80, w - 24, p.activeListings() >= p.maxActiveListings() ? RED : GREEN);
        String delivery = Component.translatable("Delivery storage {0} item(s)", p.deliveryCount()).getString() + "  " + p.deliveryPreview();
        g.drawString(font, trimToWidth(delivery, w - 42), left + 9, y + 92, MUTED, false);
        g.drawString(font, Component.translatable("Blocked Actions"), left, controls - 13, TEXT, false);
        g.drawString(font, Component.translatable("Reason"), left, controls + 28, TEXT, false);
        g.drawString(font, Component.translatable("Expires"), adminBanExpiryBox.getX(), controls + 28, TEXT, false);
    }

    private void addAdminPlayerWidgets() {
        int searchY = contentTop + 8;
        int searchW = Math.max(120, contentWidth - 18);
        adminSearchBox = new AuctionEditBox(font, contentLeft, searchY, searchW, 22, Component.translatable("Search Players")).search();
        adminSearchBox.setHint(Component.translatable("Search player or UUID"));
        adminSearchBox.setValue(adminSearchDraft);
        adminSearchBox.setResponder(value -> {
            adminSearchDraft = value;
            updateAdminSearch = true;
            adminScroll = 0;
        });
        addRenderableWidget(adminSearchBox);

        int listTop = adminPlayerListTop();
        int rowH = 44;
        List<AuctionAdminDashboardPayload.Player> players = filteredAdminPlayers();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(players.size(), start + rows + 1);
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Player player = players.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom()) {
                continue;
            }
            int top = Math.max(rowY, listTop);
            int bottom = Math.min(rowY + rowH - 4, adminListBottom());
            if (bottom > top) addInvisibleButton(contentLeft, top, contentWidth - 10, bottom - top,
                    Component.literal(player.playerName()), button -> selectAdminPlayer(player));
        }
    }

    private void addAdminBannedEntryWidgets() {
        int inputW = Math.max(120, contentWidth - 128);
        adminBannedEntryBox = new AuctionEditBox(font, contentLeft, contentTop + 8, inputW, 22, Component.translatable("Banned Entry"));
        adminBannedEntryBox.setHint(Component.literal("minecraft:bedrock, #minecraft:shulker_boxes, @modid"));
        adminBannedEntryBox.setValue(adminBannedEntryDraft);
        adminBannedEntryBox.setResponder(value -> adminBannedEntryDraft = value);
        addRenderableWidget(adminBannedEntryBox);
        addAuctionButton(contentLeft + inputW + 8, contentTop + 8, 92, 22, "Add", AuctionButton.Style.GREEN, button -> sendAdminBannedEntryAction("ADD_BANNED_ENTRY", adminBannedEntryDraft));

        int listTop = contentTop + 44;
        int rowH = 36;
        List<AuctionAdminDashboardPayload.BannedEntry> entries = adminDashboard().bannedEntries();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(entries.size(), start + rows + 1);
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.BannedEntry entry = entries.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom()) {
                continue;
            }
            AuctionButton remove = addAuctionButton(contentLeft + contentWidth - 86, rowY + 7, 70, 20, "Remove", AuctionButton.Style.RED, button -> sendAdminBannedEntryAction("REMOVE_BANNED_ENTRY", entry.entry()));
            setVisibleInAdminList(remove);
        }
    }

    private void addAdminSuspicionWidgets() {
        int listTop = contentTop + 30;
        int rowH = 58;
        List<AuctionAdminDashboardPayload.Suspicion> signals = adminDashboard().suspicionSignals();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(signals.size(), start + rows + 1);
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Suspicion signal = signals.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom() || signal.auctionId() == null) {
                continue;
            }
            AuctionEntrySummary entry = findAuction(payload.browseListings(), signal.auctionId());
            if (entry == null) {
                continue;
            }
            AuctionButton inspect = addAuctionButton(contentLeft + contentWidth - 92, rowY + 18, 76, 22, "Inspect", AuctionButton.Style.GRAY, button -> openBids(entry));
            setVisibleInAdminList(inspect);
        }
    }

    private void addAdminRecoveryWidgets() {
        int listTop = contentTop + 30;
        int rowH = 62;
        List<AuctionAdminDashboardPayload.Recovery> entries = adminDashboard().recoveryEntries();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(entries.size(), start + rows + 1);
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Recovery entry = entries.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom()) {
                continue;
            }
            AuctionButton release = addAuctionButton(contentLeft + contentWidth - 108, rowY + 20, 92, 22, entry.active() ? "Release" : "Released", entry.active() ? AuctionButton.Style.GREEN : AuctionButton.Style.CLAIMED, button -> sendAdminRecoveryAction(entry));
            release.active = entry.active();
            setVisibleInAdminList(release);
        }
    }

    private void addDatePickerWidgets(int x, int y, int modalW, int modalH) {
        DatePickerLayout layout = datePickerLayout(x, y, modalW, modalH);
        YearMonth firstAllowed = YearMonth.from(LocalDate.now());
        YearMonth lastAllowed = YearMonth.from(LocalDateTime.now().plusHours(payload.rules().maxHours()).toLocalDate());

        AuctionButton previousMonth = addAuctionButton(layout.calendarX(), layout.monthY(), 24, 22, Component.literal("<"), AuctionButton.Style.GRAY, button -> {
            calendarMonth = calendarMonth.minusMonths(1);
            rebuildWidgets();
        });
        previousMonth.active = calendarMonth.isAfter(firstAllowed);

        AuctionButton nextMonth = addAuctionButton(layout.calendarX() + layout.calendarWidth() - 24, layout.monthY(), 24, 22, Component.literal(">"), AuctionButton.Style.GRAY, button -> {
            calendarMonth = calendarMonth.plusMonths(1);
            rebuildWidgets();
        });
        nextMonth.active = calendarMonth.isBefore(lastAllowed);

        LocalDate firstDay = calendarMonth.atDay(1);
        int firstCol = firstDay.getDayOfWeek().getValue() % 7;
        for (int day = 1; day <= calendarMonth.lengthOfMonth(); day++) {
            LocalDate date = calendarMonth.atDay(day);
            int index = firstCol + day - 1;
            int col = index % 7;
            int row = index / 7;
            AuctionButton dayButton = addAuctionButton(
                    layout.calendarX() + col * layout.cell(),
                    layout.dayTop() + row * layout.cell(),
                    layout.cell() - 2,
                    layout.cell() - 2,
                    Component.literal(String.valueOf(day)),
                    date.equals(selectedEndDate) ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.DARK,
                    button -> {
                        selectedEndDate = date;
                        rebuildWidgets();
                    }
            );
            dayButton.active = selectableEndDate(date);
        }

        addTimePickerWidgets(layout);

        addAuctionButton(x + 22, layout.actionY(), 120, 26, "Cancel", AuctionButton.Style.GRAY, b -> closeModal());
        applyDate = addAuctionButton(x + modalW - 142, layout.actionY(), 120, 26, "Confirm", AuctionButton.Style.GREEN, button -> {
            normalizeTimeInputs();
            modal = datePickerReturnModal == Modal.NONE ? Modal.CREATE : datePickerReturnModal;
            datePickerReturnModal = Modal.CREATE;
            rebuildWidgets();
        });
        updateDateButton();
    }

    private boolean validDuration() {
        Duration duration = selectedAuctionDuration();
        return duration.compareTo(Duration.ofMinutes(payload.rules().minMinutes())) >= 0
                && duration.compareTo(Duration.ofHours(payload.rules().maxHours())) <= 0;
    }

    private LocalDateTime defaultEnd() {
        return LocalDateTime.now().plusMinutes(Math.min(Math.max(1440, payload.rules().minMinutes() + 1), payload.rules().maxHours() * 60))
                .withSecond(0).withNano(0);
    }

    private void updateDateButton() {
        int hour = parsePositiveInt(endHourBox.getValue(), -1);
        int minute = parsePositiveInt(endMinuteBox.getValue(), -1);
        applyDate.active = hour >= 1 && hour <= 12 && minute >= 0 && minute <= 59
                && validDuration();
    }

    private DatePickerLayout datePickerLayout(int x, int y, int modalW, int modalH) {
        int actionY = y + modalH - 38;
        int monthY = y + (modalH < 270 ? 40 : 64);
        int dayTop = monthY + 40;
        int timeWidth = Math.min(180, (modalW - 40) * 45 / 100);
        int available = modalW - 40 - timeWidth;
        int cell = Math.min(30, Math.min(available / 7, (actionY - dayTop - 4) / 6));
        int calendarX = x + 14 + (available - cell * 7) / 2;
        int timeX = x + modalW - timeWidth - 14;
        int timeY = monthY + (actionY - monthY - 112) / 2;
        return new DatePickerLayout(cell, cell * 7, calendarX, monthY, dayTop - 13, dayTop, timeX, timeY, timeWidth, actionY);
    }

    private void addTimePickerWidgets(DatePickerLayout layout) {
        int hourW = (layout.timeWidth() - 54) / 2;
        int minuteW = hourW;
        int arrowH = 18;
        int inputH = 24;
        int top = layout.timeY() + 26;
        int hourX = layout.timeX() + 5;
        int minuteX = hourX + hourW + 10;
        int periodX = minuteX + minuteW + 5;
        int inputY = top + arrowH + 4;
        int downY = inputY + inputH + 4;

        addAuctionButton(hourX, top, hourW, arrowH, Component.literal("^"), AuctionButton.Style.GRAY, button -> adjustSelectedHour(1));
        endHourBox = new AuctionEditBox(font, hourX, inputY, hourW, inputH, Component.translatable("Hour"));
        endHourBox.setMaxLength(2);
        endHourBox.setFilter(this::timeNumberInput);
        endHourBox.setValue(String.valueOf(displayEndHour()));
        endHourBox.setResponder(value -> updateSelectedHourFromInput(value));
        addRenderableWidget(endHourBox);
        addAuctionButton(hourX, downY, hourW, arrowH, Component.literal("v"), AuctionButton.Style.GRAY, button -> adjustSelectedHour(-1));

        addAuctionButton(minuteX, top, minuteW, arrowH, Component.literal("^"), AuctionButton.Style.GRAY, button -> adjustSelectedMinute(1));
        endMinuteBox = new AuctionEditBox(font, minuteX, inputY, minuteW, inputH, Component.translatable("Minute"));
        endMinuteBox.setMaxLength(2);
        endMinuteBox.setFilter(this::timeNumberInput);
        endMinuteBox.setValue(twoDigit(selectedEndMinute));
        endMinuteBox.setResponder(value -> updateSelectedMinuteFromInput(value));
        addRenderableWidget(endMinuteBox);
        addAuctionButton(minuteX, downY, minuteW, arrowH, Component.literal("v"), AuctionButton.Style.GRAY, button -> adjustSelectedMinute(-1));

        addAuctionButton(periodX, inputY - 10, 29, 20, "AM", selectedEndPm() ? AuctionButton.Style.DARK : AuctionButton.Style.TAB_ACTIVE, b -> setSelectedPeriod(false));
        addAuctionButton(periodX, inputY + 14, 29, 20, "PM", selectedEndPm() ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.DARK, b -> setSelectedPeriod(true));
    }

    private int modalWidth() {
        if (modal == Modal.MARKET) return Math.min(478, panelWidth - 8);
        if (modal == Modal.BUYOUT || modal == Modal.CANCEL_LISTING || modal == Modal.ACCOUNT_SELECTOR) return Math.min(390, panelWidth - 8);
        if (modal == Modal.PICK_ITEMS || modal == Modal.CREATE || modal == Modal.RELIST || modal == Modal.CONFIRM_CREATE) return Math.min(492, panelWidth - 8);
        if (modal == Modal.BID || modal == Modal.BIDS) return Math.min(458, panelWidth - 8);
        if (modal == Modal.ADMIN_PLAYER) return Math.min(460, panelWidth - 6);
        if (panelWidth < 390 && modal != Modal.FILTER) return panelWidth - 6;
        if (modal == Modal.FILTER) return Math.min(430, panelWidth - 6);
        if (modal == Modal.MOD_FILTER) {
            return Math.min(460, panelWidth - 44);
        }
        if (modal == Modal.DATE_PICKER) return Math.min(480, panelWidth - 14);
        if (modal == Modal.ADMIN_FORCE_CANCEL) {
            return Math.min(560, panelWidth - 44);
        }
        if (modal == Modal.CONTENTS) {
            return Math.min(560, panelWidth - 44);
        }
        return Math.min(520, panelWidth - 44);
    }

    private int modalHeight() {
        if (modal == Modal.MARKET) return Math.min(292, panelHeight - 4);
        if (modal == Modal.ADMIN_FORCE_CANCEL || modal == Modal.ADMIN_PLAYER) return Math.min(252, panelHeight - 4);
        if (modal == Modal.CONFIRM_CREATE) return Math.min(panelHeight - 4, Math.min(418, 127 + confirmationHeight()));
        if (modal == Modal.PICK_ITEMS) return Math.min(234, panelHeight - 4);
        if (modal == Modal.CREATE || modal == Modal.RELIST) return Math.min(listingLayout(0, 0, modalWidth()).height(), panelHeight - 4);
        if (modal == Modal.DATE_PICKER) return Math.min(330, panelHeight - 6);
        if (modal == Modal.BID) return Math.min(288, panelHeight - 4);
        if (modal == Modal.BUYOUT) return Math.min(232, panelHeight - 4);
        if (modal == Modal.CANCEL_LISTING) return Math.min(210, panelHeight - 4);
        if (modal == Modal.ACCOUNT_SELECTOR) return Math.min(panelHeight - 6, Math.min(400, 96 + accountContentHeight()));
        if (modal == Modal.DELIVERY) return Math.min(panelHeight - 6, Math.min(420, 92 + Math.max(50, payload.deliveries().size() * 34)));
        if (modal == Modal.BIDS && selectedAuction != null) {
            int buyout = isZeroMoneyLabel(selectedAuction.buyoutPrice()) ? 0 : 16;
            return Math.min(Math.min(386, panelHeight - 4), Math.max(228, 158 + buyout + bidsContentHeight()));
        }
        if (modal == Modal.CONTENTS) return Math.min(panelHeight - 4, Math.min(430, 124 + Math.max(44, contentsHeight)));
        if (modal == Modal.FILTER) return Math.min(panelHeight - 6, Math.min(460, 92 + filterContentHeight()));
        return Math.min(460, panelHeight - 6);
    }

    private int modalX(int modalW) {
        return panelLeft + (panelWidth - modalW) / 2;
    }

    private int modalY(int modalH) {
        return panelTop + (panelHeight - modalH) / 2;
    }

    private int modalBodyTop(int modalY) {
        return modalY + (modal == Modal.CREATE || modal == Modal.RELIST ? ListingFormLayout.HEADER : 46);
    }

    private int modalBodyBottom(int modalY, int modalH) {
        return modalY + modalH - (modal == Modal.CREATE || modal == Modal.RELIST ? ListingFormLayout.FOOTER : 46);
    }

    private static boolean requiresListing(Modal target) {
        return switch (target) {
            case BIDS, BID, BUYOUT, CANCEL_LISTING, CONTENTS, RELIST, ADMIN_FORCE_CANCEL -> true;
            default -> false;
        };
    }

    void closeModal() {
        if (modal == Modal.CONFIRM_CREATE) {
            sendAuctionAction("DISCARD_CREATE", null, "", null);
            return;
        }
        if (modal == Modal.BID) {
            resetBidReview();
            bidBox = null;
        }
        if (modal == Modal.DATE_PICKER && endBeforePicker != null) {
            selectedEndDate = endBeforePicker.toLocalDate();
            selectedEndHour = endBeforePicker.getHour();
            selectedEndMinute = endBeforePicker.getMinute();
        }
        modal = switch (modal) {
            case MARKET -> marketReturn;
            case MOD_FILTER -> Modal.FILTER;
            case ACCOUNT_SELECTOR -> accountSelectorReturnModal;
            case DATE_PICKER -> datePickerReturnModal;
            case BUYOUT, CANCEL_LISTING, CONTENTS -> Modal.BIDS;
            case BID -> bidFromDetails ? Modal.BIDS : Modal.NONE;
            case CREATE -> Modal.PICK_ITEMS;
            default -> Modal.NONE;
        };
        accountSelectorReturnModal = Modal.NONE;
        rebuildWidgets();
    }

    private void resetCreateForm() {
        selectedInventorySlot = -1;
        selectedInventorySlots = new ArrayList<>();
        startingBidBox = buyoutBox = reserveBox = null;
        bundleTitleBox = null;
        descriptionBox = null;
        startingBidDraft = "";
        buyoutDraft = "";
        reserveDraft = "";
        bundleTitleDraft = "";
        descriptionDraft = "";
        sealedBidDraft = false;
        LocalDateTime initial = defaultEnd();
        selectedEndDate = initial.toLocalDate();
        selectedEndHour = initial.getHour();
        selectedEndMinute = initial.getMinute();
        calendarMonth = YearMonth.from(selectedEndDate);
    }

    private boolean selectableEndDate(LocalDate date) {
        LocalDate today = LocalDate.now();
        return !date.isBefore(today) && !date.isAfter(LocalDateTime.now().plusHours(payload.rules().maxHours()).toLocalDate());
    }

    private LocalDateTime selectedEndDateTime() {
        return selectedEndDate.atTime(selectedEndHour, selectedEndMinute);
    }

    private Duration selectedAuctionDuration() {
        return Duration.between(LocalDateTime.now(), selectedEndDateTime());
    }

    private String endDateDisplay() {
        LocalDateTime end = selectedEndDateTime();
        String month = end.getMonth().getDisplayName(TextStyle.SHORT, Locale.ROOT);
        return Component.translatable("{0} {1}, {2}", Component.translatable(month), end.getDayOfMonth(), timeLabel(end.getHour(), end.getMinute())).getString();
    }

    private String timeLabel(int hour, int minute) {
        int displayHour = hour % 12;
        if (displayHour == 0) {
            displayHour = 12;
        }
        return Component.translatable("{0}:{1} {2}", displayHour, twoDigit(minute), Component.translatable(hour < 12 ? "AM" : "PM")).getString();
    }

    private String twoDigit(int value) {
        return String.format(Locale.ROOT, "%02d", clamp(value, 0, 99));
    }

    private int displayEndHour() {
        int displayHour = selectedEndHour % 12;
        return displayHour == 0 ? 12 : displayHour;
    }

    private boolean selectedEndPm() {
        return selectedEndHour >= 12;
    }

    private void adjustSelectedHour(int delta) {
        normalizeTimeInputs();
        selectedEndHour = Math.floorMod(selectedEndHour + delta, 24);
        rebuildWidgets();
    }

    private void adjustSelectedMinute(int delta) {
        normalizeTimeInputs();
        int totalMinutes = selectedEndHour * 60 + selectedEndMinute + delta;
        int normalized = Math.floorMod(totalMinutes, 24 * 60);
        selectedEndHour = normalized / 60;
        selectedEndMinute = normalized % 60;
        rebuildWidgets();
    }

    private void setSelectedPeriod(boolean pm) {
        normalizeTimeInputs();
        if (pm && selectedEndHour < 12) {
            selectedEndHour += 12;
        } else if (!pm && selectedEndHour >= 12) {
            selectedEndHour -= 12;
        }
        rebuildWidgets();
    }

    private void normalizeTimeInputs() {
        if (endHourBox != null) {
            updateSelectedHourFromInput(endHourBox.getValue());
        }
        if (endMinuteBox != null) {
            updateSelectedMinuteFromInput(endMinuteBox.getValue());
        }
    }

    private void updateSelectedHourFromInput(String value) {
        String digits = digitsOnly(value);
        if (digits.isBlank()) {
            return;
        }
        int hour = clamp(parsePositiveInt(digits, displayEndHour()), 1, 12);
        boolean pm = selectedEndPm();
        if (hour == 12) {
            selectedEndHour = pm ? 12 : 0;
        } else {
            selectedEndHour = pm ? hour + 12 : hour;
        }
    }

    private void updateSelectedMinuteFromInput(String value) {
        String digits = digitsOnly(value);
        if (digits.isBlank()) {
            return;
        }
        selectedEndMinute = clamp(parsePositiveInt(digits, selectedEndMinute), 0, 59);
    }

    private String digitsOnly(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isDigit(c)) {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    private boolean timeNumberInput(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean moneyInput(String value) {
        if (value == null) {
            return false;
        }
        boolean dotSeen = false;
        boolean dollarSeen = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isDigit(c) || c == ',') {
                continue;
            }
            if (c == '.') {
                if (dotSeen) {
                    return false;
                }
                dotSeen = true;
                continue;
            }
            if (c == '$') {
                if (dollarSeen || i != 0) {
                    return false;
                }
                dollarSeen = true;
                continue;
            }
            return false;
        }
        return true;
    }

    private String sanitizeMoneyInput(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        boolean dotSeen = false;
        boolean dollarSeen = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isDigit(c) || c == ',') {
                builder.append(c);
            } else if (c == '.' && !dotSeen) {
                dotSeen = true;
                builder.append(c);
            } else if (c == '$' && !dollarSeen && builder.isEmpty()) {
                dollarSeen = true;
                builder.append(c);
            }
        }
        return builder.toString();
    }

    private int parsePositiveInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private List<ItemStack> selectedInventoryStacks() {
        if (minecraft == null || minecraft.player == null || selectedInventorySlots.isEmpty()) {
            return List.of();
        }
        Inventory inventory = minecraft.player.getInventory();
        return selectedInventorySlots.stream()
                .filter(slot -> slot >= 0 && slot < inventory.getContainerSize())
                .map(inventory::getItem)
                .filter(stack -> stack != null && !stack.isEmpty())
                .toList();
    }

    private boolean createSelectionIsBundle() {
        return selectedInventorySlots.size() > 1;
    }

    private boolean canRelist(AuctionEntrySummary entry) {
        return entry != null
                && entry.viewerIsSeller()
                && entry.bidCount() == 0
                && entry.canClaim()
                && !"CLAIMED".equals(normalizedState(entry))
                && !"CANCELLED".equals(normalizedState(entry));
    }

    private void openBid(AuctionEntrySummary entry) {
        bidBox = null;
        bidFromDetails = modal == Modal.BIDS;
        selectedAuction = entry;
        bidDraft = nextBidValue(entry);
        resetBidReview();
        modal = Modal.BID;
        rebuildWidgets();
    }

    private void openBids(AuctionEntrySummary entry) {
        selectedAuction = entry;
        modal = Modal.BIDS;
        bidsScroll = 0;
        rebuildWidgets();
    }

    private void openContents(AuctionEntrySummary entry) {
        selectedAuction = entry;
        modal = Modal.CONTENTS;
        contentsScroll = 0;
        rebuildWidgets();
    }

    private void openRelist(AuctionEntrySummary entry) {
        resetCreateForm();
        selectedAuction = entry;
        selectedInventorySlot = -1;
        selectedInventorySlots = new ArrayList<>();
        BigDecimal startingBid = moneyDraft(entry == null ? "" : entry.startingBid());
        BigDecimal buyout = moneyDraft(entry == null ? "" : entry.buyoutPrice());
        BigDecimal reserve = entry != null && entry.reservePriceVisible() ? moneyDraft(entry.reservePrice()) : BigDecimal.ZERO;
        startingBidDraft = startingBid.compareTo(BigDecimal.ZERO) <= 0 ? "0" : startingBid.stripTrailingZeros().toPlainString();
        buyoutDraft = buyout.compareTo(BigDecimal.ZERO) <= 0 ? "" : buyout.stripTrailingZeros().toPlainString();
        reserveDraft = reserve.compareTo(BigDecimal.ZERO) <= 0 ? "" : reserve.stripTrailingZeros().toPlainString();
        bundleTitleDraft = entry != null && entry.bundle() ? entry.itemName() : "";
        descriptionDraft = entry == null ? "" : entry.description();
        sealedBidDraft = entry != null && entry.sealedBid();
        LocalDateTime defaultEnd = defaultEnd();
        selectedEndDate = defaultEnd.toLocalDate();
        selectedEndHour = defaultEnd.getHour();
        selectedEndMinute = defaultEnd.getMinute();
        calendarMonth = YearMonth.from(selectedEndDate);
        createScroll = 0;
        datePickerReturnModal = Modal.RELIST;
        modal = Modal.RELIST;
        rebuildWidgets();
    }

    private void openAdminForceCancel(AuctionEntrySummary entry) {
        selectedAuction = entry;
        adminForceCancelReasonDraft = "";
        modal = Modal.ADMIN_FORCE_CANCEL;
        rebuildWidgets();
    }

    private void addBidIncrement(String rawIncrement) {
        if (bidBox == null) {
            return;
        }
        BigDecimal current = moneyDraft(bidBox.getValue());
        BigDecimal minimum = moneyDraft(nextBidValue(selectedAuction));
        if (current.compareTo(minimum) < 0) {
            current = minimum;
        }
        bidDraft = current.add(moneyDraft(rawIncrement)).stripTrailingZeros().toPlainString();
        bidReviewFresh = false;
        bidReviewPending = false;
        bidBox.setValue(bidDraft);
    }

    private void submitOrReviewBid() {
        bidDraft = sanitizeMoneyInput(value(bidBox, bidDraft));
        if (bidReviewFresh && bidSubmitAllowed()) {
            sendAuctionAction("BID", selectedAuction, bidDraft, null);
            resetBidReview();
            return;
        }
        reviewBid();
    }

    private void reviewBid() {
        if (selectedAuction == null || !validBidAmount()) {
            return;
        }
        bidReviewAuctionId = selectedAuction.auctionId();
        bidReviewAmount = sanitizeMoneyInput(bidDraft);
        bidReviewFresh = false;
        bidReviewPending = true;
        refreshFromServer();
    }

    private void resetBidReview() {
        bidReviewAuctionId = null;
        bidReviewAmount = "";
        bidReviewFresh = false;
        bidReviewPending = false;
    }

    private boolean bidReviewMatchesCurrent() {
        if (selectedAuction == null || bidReviewAuctionId == null) {
            return false;
        }
        String currentAmount = sanitizeMoneyInput(value(bidBox, bidDraft));
        return bidReviewAuctionId.equals(selectedAuction.auctionId())
                && !currentAmount.isBlank()
                && currentAmount.equals(sanitizeMoneyInput(bidReviewAmount));
    }

    private boolean validBidAmount() {
        BigDecimal value = moneyDraft(bidDraft);
        return !bidDraft.isBlank() && value.signum() > 0 && value.stripTrailingZeros().scale() <= 0
                && value.compareTo(moneyDraft(nextBidValue(selectedAuction))) >= 0;
    }

    private boolean invalidBid() {
        AuctionAccountSummary account = selectedAccount();
        return !account.present() || account.frozen() || !validBidAmount() || bidRemainingBalance().signum() < 0;
    }

    private boolean bidSubmitAllowed() {
        return bidReviewMatchesCurrent() && !invalidBid();
    }

    private BigDecimal bidRemainingBalance() {
        return moneyDraft(selectedAccount().balance()).subtract(moneyDraft(bidDraft));
    }

    private String bidReviewStatus() {
        if (selectedAuction == null) {
            return "";
        }
        if (bidReviewPending) {
            return Component.translatable("Refreshing UBS account snapshot...").getString();
        }
        if (!selectedAccount().present()) {
            return Component.translatable("UBS account unavailable.").getString();
        }
        if (selectedAccount().frozen()) {
            return Component.translatable("UBS account is frozen.").getString();
        }
        if (moneyDraft(bidDraft).stripTrailingZeros().scale() > 0) return Component.translatable("Bids must use whole dollars.").getString();
        if (!validBidAmount()) {
            return Component.translatable("Bid is below the minimum.").getString();
        }
        BigDecimal remaining = bidRemainingBalance();
        if (remaining.compareTo(BigDecimal.ZERO) < 0) {
            return Component.translatable("Insufficient funds by {0}.", UasMoneyFormatter.exact(remaining.abs())).getString();
        }
        return bidReviewFresh && bidReviewMatchesCurrent()
                ? Component.translatable("Account refreshed. Confirm to submit.").getString()
                : Component.translatable("Review refreshes your UBS balance before submitting.").getString();
    }

    private int bidReviewStatusColor() {
        if (bidReviewFresh && bidSubmitAllowed()) {
            return 0xFF55FF55;
        }
        if (bidReviewPending) {
            return 0xFFFFD966;
        }
        return invalidBid() ? 0xFFFF6666 : MUTED;
    }

    private String bidAccountLabel() {
        return accountLabel(selectedAccount());
    }

    private String accountLabel(AuctionAccountSummary account) {
        if (!account.present()) {
            return Component.translatable("No UBS account").getString();
        }
        String type = account.accountTypeLabel() == null || account.accountTypeLabel().isBlank()
                ? Component.translatable("UBS account").getString()
                : account.accountTypeLabel();
        UUID accountId = account.accountId();
        return type + (accountId == null ? "" : " " + accountId.toString().substring(0, 8));
    }

    private List<AuctionAccountSummary> accountOptions() {
        if (payload == null || payload.accounts() == null || payload.accounts().isEmpty()) {
            return payload != null && payload.account() != null && payload.account().present()
                    ? List.of(payload.account())
                    : List.of();
        }
        return payload.accounts().stream()
                .filter(account -> account != null && account.present())
                .toList();
    }

    private AuctionAccountSummary selectedAccount() {
        ensureSelectedAccount();
        if (selectedAccountId != null) {
            for (AuctionAccountSummary account : accountOptions()) {
                if (selectedAccountId.equals(account.accountId())) {
                    return account;
                }
            }
        }
        return payload == null || payload.account() == null ? AuctionAccountSummary.EMPTY : payload.account();
    }

    private void ensureSelectedAccount() {
        List<AuctionAccountSummary> options = accountOptions();
        if (options.isEmpty()) {
            selectedAccountId = null;
            return;
        }
        if (selectedAccountId != null) {
            for (AuctionAccountSummary account : options) {
                if (selectedAccountId.equals(account.accountId())) {
                    return;
                }
            }
        }
        selectedAccountId = options.stream()
                .filter(AuctionAccountSummary::primary)
                .findFirst()
                .orElse(options.getFirst())
                .accountId();
    }

    private UUID selectedAccountIdForAction() {
        ensureSelectedAccount();
        return selectedAccountId;
    }

    private String accountSelectorButtonLabel() {
        AuctionAccountSummary account = selectedAccount();
        if (!account.present()) {
            return Component.translatable("No UBS account").getString();
        }
        return Component.translatable("Account: {0}", bidAccountLabel()).getString();
    }

    private String accountDetailLine(AuctionAccountSummary account) {
        if (account == null || !account.present()) {
            return Component.translatable("No UBS account").getString();
        }
        String bank = account.bankIdLabel().isBlank()
                ? Component.translatable("Bank unavailable").getString()
                : Component.translatable("Bank: {0}", account.bankIdLabel()).getString();
        String flags = account.primary()
                ? Component.translatable("Primary").getString()
                : Component.translatable("Secondary").getString();
        if (account.frozen()) {
            flags += " - " + Component.translatable("Frozen").getString();
        }
        return bank + " - " + flags;
    }

    private String accountSelectorRowTitle(AuctionAccountSummary account) {
        if (account == null || !account.present()) {
            return Component.translatable("No UBS account").getString();
        }
        String type = account.accountTypeLabel() == null || account.accountTypeLabel().isBlank()
                ? Component.translatable("UBS account").getString()
                : account.accountTypeLabel();
        return Component.translatable("{0} - {1}", type, account.balance()).getString();
    }

    void openAccountSelector() {
        accountSelectorReturnModal = modal == Modal.NONE ? Modal.BID : modal;
        modal = Modal.ACCOUNT_SELECTOR;
        accountScroll = 0;
        rebuildWidgets();
    }

    private void chooseAccount(AuctionAccountSummary account) {
        if (account == null || !account.present()) {
            return;
        }
        selectedAccountId = account.accountId();
        resetBidReview();
        modal = accountSelectorReturnModal == Modal.ACCOUNT_SELECTOR ? Modal.NONE : accountSelectorReturnModal;
        accountSelectorReturnModal = Modal.NONE;
        rebuildWidgets();
    }

    private AuctionEntrySummary findAuction(AuctionSnapshotPayload source, UUID auctionId) {
        if (source == null || auctionId == null) {
            return selectedAuction;
        }
        AuctionEntrySummary found = findAuction(source.browseListings(), auctionId);
        if (found != null) {
            return found;
        }
        found = findAuction(source.myBids(), auctionId);
        if (found != null) {
            return found;
        }
        found = findAuction(source.myAuctions(), auctionId);
        if (found != null) {
            return found;
        }
        found = findAuction(source.dashboardListings(), auctionId);
        return found;
    }

    private AuctionEntrySummary findAuction(List<AuctionEntrySummary> entries, UUID auctionId) {
        if (entries == null || auctionId == null) {
            return null;
        }
        for (AuctionEntrySummary entry : entries) {
            if (entry != null && auctionId.equals(entry.auctionId())) {
                return entry;
            }
        }
        return null;
    }

    private void sendCreateAction() {
        startingBidDraft = sanitizeMoneyInput(value(startingBidBox, startingBidDraft));
        buyoutDraft = sanitizeMoneyInput(value(buyoutBox, buyoutDraft));
        reserveDraft = sanitizeMoneyInput(value(reserveBox, reserveDraft));
        bundleTitleDraft = value(bundleTitleBox, bundleTitleDraft);
        descriptionDraft = value(descriptionBox, descriptionDraft);
        PacketDistributor.sendToServer(new AuctionActionPayload(
                "PREPARE_CREATE",
                null,
                null,
                selectedInventorySlot,
                selectedInventorySlots,
                createSelectionIsBundle() ? bundleTitleDraft : "",
                "",
                startingBidDraft,
                buyoutDraft,
                reserveDraft,
                sealedBidDraft ? "sealed_bid" : "normal",
                Math.max(1, (int) Duration.between(LocalDateTime.now(), selectedEndDateTime()).toHours()),
                selectedEndDateTime().toString(),
                descriptionDraft,
                searchValue(),
                category.name(),
                sort.name(),
                minPriceValue(),
                maxPriceValue(),
                maxHoursLeft,
                selectedModId,
                selectedAccountIdForAction(),
                payload.adminMode()
        ));
        dismissModalAfterServerAction();
    }

    private void sendRelistAction() {
        if (selectedAuction == null) {
            closeModal();
            return;
        }
        startingBidDraft = sanitizeMoneyInput(value(startingBidBox, startingBidDraft));
        buyoutDraft = sanitizeMoneyInput(value(buyoutBox, buyoutDraft));
        reserveDraft = sanitizeMoneyInput(value(reserveBox, reserveDraft));
        descriptionDraft = value(descriptionBox, descriptionDraft);
        PacketDistributor.sendToServer(new AuctionActionPayload(
                "RELIST",
                selectedAuction.auctionId(),
                null,
                -1,
                List.of(),
                selectedAuction.bundle() ? selectedAuction.itemName() : "",
                "",
                startingBidDraft,
                buyoutDraft,
                reserveDraft,
                sealedBidDraft ? "sealed_bid" : "normal",
                Math.max(1, (int) Duration.between(LocalDateTime.now(), selectedEndDateTime()).toHours()),
                selectedEndDateTime().toString(),
                descriptionDraft,
                searchValue(),
                category.name(),
                sort.name(),
                minPriceValue(),
                maxPriceValue(),
                maxHoursLeft,
                selectedModId,
                selectedAccountIdForAction(),
                payload.adminMode()
        ));
        dismissModalAfterServerAction();
    }

    private void sendAuctionAction(String action, AuctionEntrySummary entry, String amount, UUID deliveryId) {
        PacketDistributor.sendToServer(new AuctionActionPayload(
                action,
                entry == null ? null : entry.auctionId(),
                deliveryId,
                -1,
                List.of(),
                "",
                amount == null ? "" : sanitizeMoneyInput(amount),
                "",
                "",
                "",
                "",
                0,
                "",
                "",
                searchValue(),
                category.name(),
                sort.name(),
                minPriceValue(),
                maxPriceValue(),
                maxHoursLeft,
                selectedModId,
                selectedAccountIdForAction(),
                payload.adminMode()
        ));
        dismissModalAfterServerAction();
    }

    private void sendAdminAuctionAction(String action, AuctionEntrySummary entry) {
        PacketDistributor.sendToServer(new AuctionAdminActionPayload(
                action,
                entry == null ? null : entry.auctionId(),
                null,
                "",
                false,
                false,
                false,
                false,
                "",
                "",
                ""
        ));
        dismissModalAfterServerAction();
    }

    private void sendAdminForceCancelAction(boolean recoverItems) {
        if (selectedAuction == null) {
            return;
        }
        String reason = value(adminForceCancelReasonBox, adminForceCancelReasonDraft).trim();
        PacketDistributor.sendToServer(new AuctionAdminActionPayload(
                "ADMIN_FORCE_CANCEL",
                selectedAuction.auctionId(),
                null,
                "",
                false,
                false,
                false,
                false,
                reason,
                "",
                recoverItems ? "recover" : "return"
        ));
        dismissModalAfterServerAction();
    }

    private void sendAdminRecoveryAction(AuctionAdminDashboardPayload.Recovery recovery) {
        if (recovery == null || recovery.recoveryId() == null || !recovery.active()) {
            return;
        }
        PacketDistributor.sendToServer(new AuctionAdminActionPayload(
                "ADMIN_RELEASE_RECOVERY",
                recovery.recoveryId(),
                null,
                "",
                false,
                false,
                false,
                false,
                "Admin recovery release",
                "",
                ""
        ));
    }

    private void sendAdminBanAction(String action, AuctionAdminDashboardPayload.Player player) {
        if (player == null) {
            return;
        }
        PacketDistributor.sendToServer(new AuctionAdminActionPayload(
                action,
                null,
                player.playerId(),
                player.playerName(),
                adminBlockCreate,
                adminBlockBid,
                adminBlockBuyout,
                adminBlockWatch,
                value(adminBanReasonBox, adminBanReasonDraft),
                value(adminBanExpiryBox, adminBanExpiryDraft),
                ""
        ));
    }

    private void sendAdminBannedEntryAction(String action, String entry) {
        PacketDistributor.sendToServer(new AuctionAdminActionPayload(
                action,
                null,
                null,
                "",
                false,
                false,
                false,
                false,
                "",
                "",
                entry == null ? "" : entry
        ));
        if ("ADD_BANNED_ENTRY".equals(action)) {
            adminBannedEntryDraft = "";
        }
    }

    private void refreshFromServer() {
        searchRefreshDelay = 0;
        PacketDistributor.sendToServer(AuctionActionPayload.refresh(
                searchValue(),
                category.name(),
                sort.name(),
                minPriceValue(),
                maxPriceValue(),
                maxHoursLeft,
                selectedModId,
                payload.adminMode()
        ));
    }

    private void scheduleSearchRefresh() {
        searchRefreshDelay = SEARCH_REFRESH_DEBOUNCE_TICKS;
    }

    private void dismissModalAfterServerAction() {
        modal = Modal.NONE;
        rebuildWidgets();
    }

    private boolean purgeStaleModalWidgetsIfNeeded() {
        if (modal != Modal.NONE) {
            return false;
        }
        if (renderables.size() <= modalRenderableStart && children().size() <= modalChildStart) {
            return false;
        }
        rebuildWidgets();
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        purgeStaleModalWidgetsIfNeeded();
        hoveredItem = null;
        scrollBar = null;
        clearCreateHelpHover();
        renderAuctionBackdrop(graphics);
        renderPanel(graphics);
        renderHeader(graphics);
        renderContent(graphics, mouseX, mouseY);
        if (modal == Modal.NONE) {
            renderWidgetRange(graphics, 0, modalRenderableStart, mouseX, mouseY, partialTick);
            if (hoveredItem != null) graphics.renderTooltip(font, hoveredItem, mouseX, mouseY);
            return;
        }

        renderWidgetRange(graphics, 0, modalRenderableStart, -1, -1, partialTick);
        graphics.flush();

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        scrollBar = null;
        renderModal(graphics, mouseX, mouseY);
        graphics.pose().popPose();
        graphics.flush();

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 500.0F);
        renderWidgetRange(graphics, modalRenderableStart, renderables.size(), mouseX, mouseY, partialTick);
        graphics.pose().popPose();

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 650.0F);
        renderCreateHelpTooltip(graphics, mouseX, mouseY);
        if (hoveredItem != null) graphics.renderTooltip(font, hoveredItem, mouseX, mouseY);
        graphics.pose().popPose();
    }

    private void renderWidgetRange(GuiGraphics graphics, int start, int end, int mouseX, int mouseY, float partialTick) {
        int safeStart = Math.max(0, Math.min(start, renderables.size()));
        int safeEnd = Math.max(safeStart, Math.min(end, renderables.size()));
        for (int i = safeStart; i < safeEnd; i++) {
            Renderable renderable = renderables.get(i);
            if (renderable instanceof AbstractWidget widget && widget.visible && scrollingWidgets.contains(widget)) {
                int y = modalY(modalHeight());
                graphics.enableScissor(0, modalBodyTop(y), width, modalBodyBottom(y, modalHeight()));
                renderable.render(graphics, mouseX, inModalBody(mouseY) ? mouseY : -1, partialTick);
                graphics.disableScissor();
            } else {
                renderable.render(graphics, mouseX, mouseY, partialTick);
            }
        }
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Keep the auction screen readable over the world without Minecraft's global screen blur.
    }

    private void renderAuctionBackdrop(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xB0000000);
    }

    private void renderPanel(GuiGraphics graphics) {
        AuctionTheme.frame(graphics, panelLeft, panelTop, panelWidth, panelHeight);
    }

    private void renderHeader(GuiGraphics graphics) {
        if (payload.adminMode()) {
            renderAdminHeader(graphics);
            return;
        }
        int x = market.x(), right = market.right();
        boolean narrow = panelWidth < 450;
        int titleY = market.navY() - 24;
        int inset = Math.max(7, market.inset() - 2);
        graphics.fill(panelLeft + inset, panelTop + 7, panelLeft + panelWidth - inset, market.cardsY() - 4, HEADER);
        graphics.drawString(font, Component.translatable("AUCTION HOUSE").withStyle(ChatFormatting.BOLD),
                x + 5, titleY, HEADING, false);
        AuctionAccountSummary account = payload.account().present() ? payload.account() : selectedAccount();
        int accountWidth = market.span() - toolsWidth() - 5 - (narrow ? 48 : 64 + Math.min(115, panelWidth / 5)) - 14;
        String balance = Component.translatable("No UBS account").getString();
        if (account.present()) {
            String full = Component.translatable("{0} Primary Account: {1}", localPlayerName(), account.balance()).getString();
            balance = font.width(full) <= accountWidth ? full : account.balance();
        }
        graphics.drawString(font, trimToWidth(balance, accountWidth), x + 5, titleY + 11, account.present() ? GREEN : RED, false);
        if (narrow && !payload.deliveries().isEmpty()) graphics.fill(right - 26, titleY, right - 22, titleY + 4, GOLD);

        int y = market.footerY() + 5;
        graphics.drawCenteredString(font, (marketPage + 1) + " / " + pageCount, right - 48, y, MUTED);
        if (payload.message().isBlank()) {
            int first = marketCount == 0 ? 0 : marketPage * market.capacity() + 1;
            int last = Math.min(marketCount, (marketPage + 1) * market.capacity());
            Component range = Component.translatable("Listings {0}-{1} of {2}", first, last, marketCount);
            graphics.drawString(font, range, x + 1, y, MUTED, false);
            Component hint = Component.translatable("Click a listing for details");
            if (marketCount > 0 && contentWidth > font.width(range) + font.width(hint) + 145) {
                graphics.drawString(font, hint, x + (contentWidth - font.width(hint)) / 2, y, MUTED, false);
            }
        } else {
            String message = net.austizz.ultimate_auction_system.i18n.UasTranslations.literal(payload.message()).getString();
            graphics.drawString(font, trimToWidth(message, contentWidth - 104), x + 1, y, payload.success() ? GREEN : RED, false);
        }
    }

    private void renderAdminHeader(GuiGraphics graphics) {
        int left = panelLeft + 14;
        int top = panelTop + 21;
        int end = panelLeft + panelWidth - (panelWidth < 430 ? 66 : 166);
        graphics.fill(panelLeft + 10, panelTop + 9, panelLeft + panelWidth - 10, panelTop + adminLayout.contentTop() - 6, HEADER);
        var title = Component.translatable("UAS ADMIN DASHBOARD").withStyle(ChatFormatting.BOLD);
        graphics.drawString(font, title, left + 4, top - 3, HEADING, false);
        if (!adminDashboard().generatedAt().isBlank()) {
            var stamp = Component.translatable("Updated {0}", readableDateTime(adminDashboard().generatedAt()));
            if (font.width(title) + font.width(stamp) + 15 < end - left) {
                graphics.drawString(font, stamp, end - font.width(stamp), top - 3, TEXT, false);
            }
        }
        if (!payload.message().isBlank()) {
            String message = trimToWidth(net.austizz.ultimate_auction_system.i18n.UasTranslations.literal(payload.message()).getString(), panelWidth - 32);
            graphics.drawString(font, message, left, contentTop - 16, payload.success() ? GREEN : RED, false);
        }
    }

    private void renderAdminContent(GuiGraphics graphics, int mouseX, int mouseY) {
        if (adminLayout.sidebar()) {
            graphics.fill(panelLeft + 10, contentTop - 4, panelLeft + 136, panelTop + panelHeight - 10, 0xFF191919);
        }
        graphics.fill(contentLeft - 4, contentTop - 4, contentLeft + contentWidth + 4, contentTop + contentHeight + 4, 0xFF242424);
        graphics.fill(contentLeft, contentTop, contentLeft + contentWidth, contentTop + contentHeight, 0xFF303030);

        switch (adminSection) {
            case OVERVIEW -> renderAdminOverview(graphics, mouseX, mouseY);
            case AUCTIONS -> renderAdminAuctionList(graphics, mouseX, mouseY, "All Auctions");
            case PLAYERS -> renderAdminPlayers(graphics);
            case ECONOMY -> renderAdminEconomy(graphics, mouseX, mouseY);
            case MODERATION -> renderAdminModeration(graphics, mouseX, mouseY);
            case SUSPICION -> renderAdminSuspicion(graphics);
            case BANNED_ITEMS -> renderAdminBannedItems(graphics);
            case RECOVERY -> renderAdminRecovery(graphics);
            case AUDIT -> renderAdminAudit(graphics);
        }
    }

    private void renderAdminOverview(GuiGraphics graphics, int mouseX, int mouseY) {
        int y = contentTop + 14 - adminScroll;
        String hoverText = null;
        graphics.enableScissor(contentLeft, contentTop, contentLeft + contentWidth, contentTop + contentHeight);
        renderAdminStatsGrid(graphics, contentLeft + 12, y, contentWidth - 24, true);
        y += adminStatsGridHeight(true) + 18;
        hoverText = renderAdminEconomyChart(graphics, contentLeft + 12, y, contentWidth - 24, 156, mouseX, mouseY);
        y += 174;
        graphics.drawString(font, Component.translatable("Moderation Queues").withStyle(ChatFormatting.BOLD), contentLeft + 12, y, 0xFFFFFFFF, false);
        y += 20;
        y = renderAdminQueuePreview(graphics, "Now Restricted", adminDashboard().restrictedListings(), y);
        y = renderAdminQueuePreview(graphics, "Failed Settlements", adminDashboard().failedSettlements(), y + 8);
        graphics.disableScissor();
        if (hoverText != null) {
            graphics.renderTooltip(font, Component.literal(hoverText), mouseX, mouseY);
        }
        renderScrollBar(graphics, contentLeft + contentWidth - 6, contentTop, contentTop + contentHeight, adminScroll, adminContentHeight(), contentHeight);
    }

    private void renderAdminEconomy(GuiGraphics graphics, int mouseX, int mouseY) {
        int y = contentTop + 14 - adminScroll;
        String hoverText = null;
        graphics.enableScissor(contentLeft, contentTop, contentLeft + contentWidth, contentTop + contentHeight);
        hoverText = renderAdminEconomyChart(graphics, contentLeft + 12, y, contentWidth - 24, 176, mouseX, mouseY);
        y += 196;
        renderAdminStatsGrid(graphics, contentLeft + 12, y, contentWidth - 24, false);
        y += adminStatsGridHeight(false) + 12;
        renderAdminEconomyReports(graphics, contentLeft + 12, y, contentWidth - 24);
        graphics.disableScissor();
        if (hoverText != null) {
            graphics.renderTooltip(font, Component.literal(hoverText), mouseX, mouseY);
        }
        renderScrollBar(graphics, contentLeft + contentWidth - 6, contentTop, contentTop + contentHeight, adminScroll, adminContentHeight(), contentHeight);
    }

    private String renderAdminEconomyChart(GuiGraphics graphics, int x, int y, int w, int h, int mouseX, int mouseY) {
        renderAdminCard(graphics, x, y, w, h);
        graphics.drawString(font, Component.translatable("Economy Flow").withStyle(ChatFormatting.BOLD), x + 10, y + 10, 0xFFFFAA00, false);
        List<AuctionAdminDashboardPayload.Stats> stats = adminDashboard().stats();
        if (stats.isEmpty()) {
            graphics.drawString(font, Component.translatable("No economy data yet"), x + 10, y + 34, 0xFFBDBDBD, false);
            return null;
        }

        int legendY = y + 28;
        int legendX = x + 10;
        legendX = renderChartLegend(graphics, legendX, legendY, "Bids", 0xFFFFD700);
        legendX = renderChartLegend(graphics, legendX + 10, legendY, "Sales", 0xFF55FF55);
        legendX = renderChartLegend(graphics, legendX + 10, legendY, "Fees", 0xFFFFAA00);
        renderChartLegend(graphics, legendX + 10, legendY, "Tax", 0xFFFF6666);

        BigDecimal max = BigDecimal.ONE;
        for (AuctionAdminDashboardPayload.Stats stat : stats) {
            for (ChartMetric metric : economyMetrics(stat)) {
                max = max.max(metric.value());
            }
        }

        int rowTop = y + 48;
        int rowH = Math.max(28, (h - 58) / Math.max(1, stats.size()));
        int labelW = Math.min(82, Math.max(46, w / 5));
        int barX = x + labelW + 16;
        int barW = Math.max(36, w - labelW - 34);
        String hoverText = null;
        for (int i = 0; i < stats.size(); i++) {
            AuctionAdminDashboardPayload.Stats stat = stats.get(i);
            int statY = rowTop + i * rowH;
            graphics.drawString(font, Component.literal(trimToWidth(Component.translatable(stat.label()).getString(), labelW)), x + 10, statY + 8, 0xFFE0E0E0, false);
            List<ChartMetric> metrics = economyMetrics(stat);
            int barH = Math.max(3, Math.min(5, (rowH - 8) / Math.max(1, metrics.size())));
            int gap = Math.max(2, (rowH - 8 - metrics.size() * barH) / Math.max(1, metrics.size()));
            int metricY = statY + 4;
            for (ChartMetric metric : metrics) {
                int valueW = metric.value().compareTo(BigDecimal.ZERO) <= 0
                        ? 1
                        : metric.value()
                        .multiply(BigDecimal.valueOf(barW))
                        .divide(max, 0, RoundingMode.HALF_UP)
                        .intValue();
                graphics.fill(barX, metricY, barX + barW, metricY + barH, 0xFF151515);
                graphics.fill(barX, metricY, barX + Math.min(barW, valueW), metricY + barH, metric.color());
                if (mouseX >= barX && mouseX <= barX + barW && mouseY >= metricY && mouseY <= metricY + barH
                        && mouseY >= contentTop && mouseY <= contentTop + contentHeight) {
                    hoverText = Component.translatable("{0} {1}: {2}", Component.translatable(stat.label()), Component.translatable(metric.label()), metric.display()).getString();
                }
                metricY += barH + gap;
            }
        }
        return hoverText;
    }

    private int renderChartLegend(GuiGraphics graphics, int x, int y, String label, int color) {
        graphics.fill(x, y + 2, x + 8, y + 10, color);
        String translated = Component.translatable(label).getString();
        graphics.drawString(font, Component.literal(translated), x + 12, y + 2, 0xFFBDBDBD, false);
        return x + 12 + font.width(translated);
    }

    private List<ChartMetric> economyMetrics(AuctionAdminDashboardPayload.Stats stat) {
        return List.of(
                new ChartMetric("Bids", 0xFFFFD700, moneyDraft(stat.bidVolume()), stat.bidVolume()),
                new ChartMetric("Sales", 0xFF55FF55, moneyDraft(stat.soldValue()), stat.soldValue()),
                new ChartMetric("Fees", 0xFFFFAA00, moneyDraft(stat.estimatedListingFees()), stat.estimatedListingFees()),
                new ChartMetric("Tax", 0xFFFF6666, moneyDraft(stat.estimatedSalesTax()), stat.estimatedSalesTax())
        );
    }

    private void renderAdminStatsGrid(GuiGraphics graphics, int x, int y, int w, boolean compact) {
        int columns = AdminLayout.statColumns(w);
        int cardW = (w + 8) / columns - 8;
        int cardH = compact ? 88 : 136;
        List<AuctionAdminDashboardPayload.Stats> stats = adminDashboard().stats();
        for (int i = 0; i < stats.size(); i++) {
            AuctionAdminDashboardPayload.Stats stat = stats.get(i);
            int col = i % columns;
            int row = i / columns;
            int cardX = x + col * (cardW + 8);
            int cardY = y + row * (cardH + 10);
            renderAdminCard(graphics, cardX, cardY, cardW, cardH);
            graphics.enableScissor(cardX + 2, cardY, cardX + cardW - 2, cardY + cardH);
            graphics.drawString(font, Component.translatable(stat.label()).withStyle(ChatFormatting.BOLD), cardX + 10, cardY + 10, 0xFFFFAA00, false);
            drawMetric(graphics, Component.translatable("Created {0}  Active {1}", stat.auctionsCreated(), stat.activeAuctions()), cardX, cardY + 28, cardW, TEXT);
            drawMetric(graphics, Component.translatable("Sold {0}  Cancelled {1}", stat.soldAuctions(), stat.cancelledAuctions()), cardX, cardY + 42, cardW, MUTED);
            graphics.drawString(font, Component.translatable("Bids {0}", stat.bidVolume()), cardX + 10, cardY + 58, 0xFFFFD700, false);
            graphics.drawString(font, Component.translatable("Sales {0}", stat.soldValue()), cardX + 10, cardY + 72, 0xFF55FF55, false);
            if (!compact) {
                graphics.drawString(font, Component.translatable("Fees {0}", stat.estimatedListingFees()), cardX + 10, cardY + 90, 0xFFFFD700, false);
                graphics.drawString(font, Component.translatable("Tax {0}", stat.estimatedSalesTax()), cardX + 10, cardY + 104, 0xFFFFD700, false);
                graphics.drawString(font, Component.translatable("Avg {0}", stat.averageSale()), cardX + 10, cardY + 118, 0xFFE0E0E0, false);
            }
            graphics.disableScissor();
        }
    }

    private void drawMetric(GuiGraphics graphics, Component label, int x, int y, int w, int color) {
        float scale = Math.min(1F, (w - 16F) / Math.max(1, font.width(label)));
        graphics.pose().pushPose();
        graphics.pose().translate(x + 9, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, label, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private int adminStatsGridHeight(boolean compact) {
        int columns = AdminLayout.statColumns(contentWidth - 24);
        int rows = Math.ceilDiv(adminDashboard().stats().size(), columns);
        return rows * (compact ? 98 : 146);
    }

    private int renderAdminQueuePreview(GuiGraphics graphics, String title, List<AuctionEntrySummary> entries, int y) {
        renderAdminCard(graphics, contentLeft + 12, y, contentWidth - 24, 58);
        graphics.drawString(font, Component.translatable(title).withStyle(ChatFormatting.BOLD), contentLeft + 22, y + 10, 0xFFFFFFFF, false);
        String detail = entries.isEmpty()
                ? Component.translatable("No auctions in this queue").getString()
                : Component.translatable("{0} auction(s), first: {1}", entries.size(), entries.getFirst().itemName()).getString();
        graphics.drawString(font, Component.literal(trimToWidth(detail, contentWidth - 56)), contentLeft + 22, y + 30, entries.isEmpty() ? 0xFF9E9E9E : 0xFFFFD700, false);
        return y + 66;
    }

    private void renderAdminEconomyReports(GuiGraphics graphics, int x, int y, int w) {
        List<AuctionAdminDashboardPayload.EconomyReport> reports = adminDashboard().economyReports();
        if (reports.isEmpty()) {
            return;
        }
        int columns = w >= 620 ? 3 : 1;
        int cardW = columns == 1 ? w : (w - 16) / 3;
        int cardH = 116;
        for (int i = 0; i < reports.size(); i++) {
            AuctionAdminDashboardPayload.EconomyReport report = reports.get(i);
            int col = i % columns;
            int row = i / columns;
            int cardX = x + col * (cardW + 8);
            int cardY = y + row * (cardH + 10);
            renderAdminCard(graphics, cardX, cardY, cardW, cardH);
            graphics.drawString(font, Component.translatable("Economy Report: {0}", Component.translatable(report.label())).withStyle(ChatFormatting.BOLD), cardX + 10, cardY + 10, 0xFFFFAA00, false);
            graphics.drawString(font, Component.translatable("Active {0}  Sold {1}  Failed {2}", report.activeListings(), report.completedSales(), report.failedSettlements()), cardX + 10, cardY + 28, 0xFFE0E0E0, false);
            graphics.drawString(font, Component.translatable("Gross {0}  Fees {1}", report.grossVolume(), report.fees()), cardX + 10, cardY + 42, 0xFFFFD700, false);
            graphics.drawString(font, Component.translatable("Taxes {0}", report.taxes()), cardX + 10, cardY + 56, 0xFFFF6666, false);
            renderTopEconomyRow(graphics, "Top seller: {0}", report.topSellers(), cardX + 10, cardY + 72, cardW - 20);
            renderTopEconomyRow(graphics, "Top category: {0}", report.topCategories(), cardX + 10, cardY + 86, cardW - 20);
            renderTopEconomyRow(graphics, "Top item: {0}", report.topItems(), cardX + 10, cardY + 100, cardW - 20);
        }
    }

    private void renderTopEconomyRow(GuiGraphics graphics,
                                     String labelKey,
                                     List<AuctionAdminDashboardPayload.EconomyRow> rows,
                                     int x,
                                     int y,
                                     int w) {
        String value = rows.isEmpty()
                ? Component.translatable("None").getString()
                : Component.translatable("{0} ({1}, {2})", rows.getFirst().label(), rows.getFirst().count(), rows.getFirst().amount()).getString();
        graphics.drawString(font, Component.literal(trimToWidth(Component.translatable(labelKey, value).getString(), w)), x, y, 0xFFBDBDBD, false);
    }

    private void renderAdminAuctionList(GuiGraphics graphics, int mouseX, int mouseY, String title) {
        graphics.drawString(font, Component.translatable(title).withStyle(ChatFormatting.BOLD), contentLeft + 10, contentTop + 8, 0xFFFFFFFF, false);
        renderAdminAuctionRows(graphics, mouseX, mouseY, auctionListTop());
    }

    private void renderAdminModeration(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("Flagged Auctions").withStyle(ChatFormatting.BOLD), contentLeft + 10, contentTop + 8, 0xFFFFFFFF, false);
        renderAdminAuctionRows(graphics, mouseX, mouseY, auctionListTop());
    }

    private void renderAdminSuspicion(GuiGraphics graphics) {
        int listTop = contentTop + 30;
        int rowH = 58;
        List<AuctionAdminDashboardPayload.Suspicion> signals = adminDashboard().suspicionSignals();
        graphics.drawString(font, Component.translatable("Suspicious Bid Patterns").withStyle(ChatFormatting.BOLD), contentLeft + 10, contentTop + 8, 0xFFFFFFFF, false);
        if (signals.isEmpty()) {
            graphics.drawString(font, Component.translatable("No suspicion signals."), contentLeft + 10, listTop + 16, 0xFFBDBDBD, false);
            return;
        }

        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(signals.size(), start + rows + 1);
        graphics.enableScissor(contentLeft, listTop, contentLeft + contentWidth, adminListBottom());
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Suspicion signal = signals.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom()) {
                continue;
            }
            graphics.fill(contentLeft, rowY, contentLeft + contentWidth - 10, rowY + rowH - 4, 0xFF000000);
            graphics.fill(contentLeft + 2, rowY + 2, contentLeft + contentWidth - 12, rowY + rowH - 6, 0xFF241F16);
            int textW = Math.max(80, contentWidth - 130);
            graphics.drawString(font, suspicionTypeLabel(signal.type()).withStyle(ChatFormatting.BOLD), contentLeft + 10, rowY + 7, 0xFFFFD700, false);
            String target = signal.itemName().isBlank()
                    ? Component.translatable("Player: {0}", signal.primaryPlayerName()).getString()
                    : signal.itemName();
            graphics.drawString(font, Component.literal(trimToWidth(target, textW)), contentLeft + 10, rowY + 21, 0xFFE0E0E0, false);
            graphics.drawString(font, Component.literal(trimToWidth(suspicionDetail(signal).getString(), textW)), contentLeft + 10, rowY + 35, 0xFFBDBDBD, false);
            graphics.drawString(font, Component.literal(readableDateTime(signal.observedAt())), contentLeft + contentWidth - 146, rowY + 7, 0xFF9E9E9E, false);
        }
        graphics.disableScissor();
        renderScrollBar(graphics, contentLeft + contentWidth - 6, listTop, adminListBottom(), adminScroll, adminContentHeight(), Math.max(1, adminListBottom() - listTop));
    }

    private void renderAdminAuctionRows(GuiGraphics graphics, int mouseX, int mouseY, int listTop) {
        List<AuctionEntrySummary> entries = visibleEntries();
        int rowHeight = auctionRowHeight();
        int listBottom = adminListBottom();
        int start = Math.max(0, auctionScroll / rowHeight);
        int visibleRows = Math.max(1, (listBottom - listTop) / rowHeight);
        int end = Math.min(entries.size(), start + visibleRows + 2);
        if (entries.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("No admin auctions to show"), contentLeft + contentWidth / 2, listTop + 60, 0xFFDDDDDD);
            return;
        }
        graphics.enableScissor(contentLeft, listTop, contentLeft + contentWidth, listBottom);
        for (int i = start; i < end; i++) {
            AuctionEntrySummary entry = entries.get(i);
            int y = listTop + i * rowHeight - auctionScroll;
            if (y + rowHeight < listTop || y > listBottom) {
                continue;
            }
            renderAuctionRow(graphics, entry, contentLeft, y, contentWidth, rowHeight - 8, mouseX, mouseY);
        }
        graphics.disableScissor();
        renderScrollBar(graphics, contentLeft + contentWidth - 6, listTop, listBottom, auctionScroll, auctionListContentHeight(), Math.max(1, listBottom - listTop));
    }

    private void renderAdminPlayers(GuiGraphics graphics) {
        int y = adminPlayerListTop();
        List<AuctionAdminDashboardPayload.Player> players = filteredAdminPlayers();
        int rowH = 44;
        int listBottom = adminListBottom();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (listBottom - y) / rowH);
        int end = Math.min(players.size(), start + rows + 1);
        graphics.enableScissor(contentLeft, y, contentLeft + contentWidth, listBottom);
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Player player = players.get(i);
            int rowY = y + i * rowH - adminScroll;
            if (rowY + rowH < y || rowY > listBottom) {
                continue;
            }
            boolean selectedRow = player.playerId().equals(selectedAdminPlayerId);
            int fill = selectedRow ? 0xFF2F6F35 : 0xFF242424;
            graphics.fill(contentLeft, rowY, contentLeft + contentWidth - 10, rowY + rowH - 4, 0xFF000000);
            graphics.fill(contentLeft + 2, rowY + 2, contentLeft + contentWidth - 12, rowY + rowH - 6, fill);
            graphics.drawString(font, Component.literal(trimToWidth(player.playerName(), contentWidth / 2)).withStyle(ChatFormatting.BOLD), contentLeft + 10, rowY + 8, selectedRow ? 0xFFFFFFFF : 0xFFE0E0E0, false);
            graphics.drawString(font, Component.translatable("Active {0} | Bids {1} | Sold {2}", player.activeListings(), player.bidCount(), player.soldCount()), contentLeft + 10, rowY + 24, 0xFFBDBDBD, false);
            if (player.banActive()) {
                graphics.drawString(font, Component.translatable("BANNED"), contentLeft + contentWidth - 76, rowY + 14, 0xFFFF5555, false);
            }
        }
        graphics.disableScissor();
        renderScrollBar(graphics, contentLeft + contentWidth - 6, y, listBottom, adminScroll, adminContentHeight(), Math.max(1, listBottom - y));
    }

    private void renderAdminBannedItems(GuiGraphics graphics) {
        int listTop = contentTop + 44;
        int rowH = 36;
        List<AuctionAdminDashboardPayload.BannedEntry> entries = adminDashboard().bannedEntries();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(entries.size(), start + rows + 1);
        graphics.drawString(font, Component.translatable("Item id, #tag, or @modid").withStyle(ChatFormatting.BOLD), contentLeft, contentTop + 34, 0xFFBDBDBD, false);
        graphics.enableScissor(contentLeft, listTop, contentLeft + contentWidth, adminListBottom());
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.BannedEntry entry = entries.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom()) {
                continue;
            }
            graphics.fill(contentLeft, rowY, contentLeft + contentWidth - 10, rowY + rowH - 4, 0xFF000000);
            graphics.fill(contentLeft + 2, rowY + 2, contentLeft + contentWidth - 12, rowY + rowH - 6, 0xFF242424);
            graphics.drawString(font, Component.literal(entry.type()).append(Component.translatable(": ")).append(Component.literal(trimToWidth(entry.label(), contentWidth - 160))).withStyle(ChatFormatting.BOLD), contentLeft + 10, rowY + 7, 0xFFE0E0E0, false);
            graphics.drawString(font, Component.translatable("{0} active match(es)", entry.matchingActiveAuctions()), contentLeft + 10, rowY + 21, entry.matchingActiveAuctions() > 0 ? 0xFFFFD700 : 0xFF9E9E9E, false);
        }
        graphics.disableScissor();
        if (entries.isEmpty()) {
            graphics.drawString(font, Component.translatable("No banned auction entries configured."), contentLeft + 10, listTop + 12, 0xFFBDBDBD, false);
        }
        renderScrollBar(graphics, contentLeft + contentWidth - 6, listTop, adminListBottom(), adminScroll, adminContentHeight(), Math.max(1, adminListBottom() - listTop));
    }

    private void renderAdminRecovery(GuiGraphics graphics) {
        int listTop = contentTop + 30;
        int rowH = 62;
        List<AuctionAdminDashboardPayload.Recovery> entries = adminDashboard().recoveryEntries();
        graphics.drawString(font, Component.translatable("Admin Recovery Storage").withStyle(ChatFormatting.BOLD), contentLeft + 10, contentTop + 8, 0xFFFFFFFF, false);
        if (entries.isEmpty()) {
            graphics.drawString(font, Component.translatable("No recovered items in storage."), contentLeft + 10, listTop + 16, 0xFFBDBDBD, false);
            return;
        }

        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - listTop) / rowH);
        int end = Math.min(entries.size(), start + rows + 1);
        graphics.enableScissor(contentLeft, listTop, contentLeft + contentWidth, adminListBottom());
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Recovery entry = entries.get(i);
            int rowY = listTop + i * rowH - adminScroll;
            if (rowY + rowH < listTop || rowY > adminListBottom()) {
                continue;
            }
            int fill = entry.active() ? 0xFF242424 : 0xFF1D301F;
            graphics.fill(contentLeft, rowY, contentLeft + contentWidth - 10, rowY + rowH - 4, 0xFF000000);
            graphics.fill(contentLeft + 2, rowY + 2, contentLeft + contentWidth - 12, rowY + rowH - 6, fill);
            int textW = Math.max(80, contentWidth - 150);
            graphics.drawString(font, Component.literal(trimToWidth(entry.itemName(), textW)).withStyle(ChatFormatting.BOLD), contentLeft + 10, rowY + 8, 0xFFFFAA00, false);
            graphics.drawString(font, Component.translatable("Seller: {0}", entry.sellerName()), contentLeft + 10, rowY + 22, 0xFFBDBDBD, false);
            graphics.drawString(font, Component.translatable("Recovered by {0}", entry.adminName()), contentLeft + 10, rowY + 36, 0xFFE0E0E0, false);
            String reason = Component.translatable("Reason: {0}", entry.reason()).getString();
            graphics.drawString(font, Component.literal(trimToWidth(reason, textW)), contentLeft + Math.min(260, contentWidth / 2), rowY + 22, 0xFFBDBDBD, false);
            String status = entry.active()
                    ? Component.translatable("Active recovery item").getString()
                    : Component.translatable("Released by {0}", entry.releasedByName()).getString();
            graphics.drawString(font, Component.literal(trimToWidth(status, Math.max(80, textW / 2))), contentLeft + Math.min(260, contentWidth / 2), rowY + 36, entry.active() ? 0xFFFFD700 : 0xFF55FF55, false);
        }
        graphics.disableScissor();
        renderScrollBar(graphics, contentLeft + contentWidth - 6, listTop, adminListBottom(), adminScroll, adminContentHeight(), Math.max(1, adminListBottom() - listTop));
    }

    private void renderAdminAudit(GuiGraphics graphics) {
        int y = contentTop + 12;
        int rowH = 46;
        List<AuctionAdminDashboardPayload.Audit> audit = adminDashboard().auditLog();
        int start = Math.max(0, adminScroll / rowH);
        int rows = Math.max(1, (adminListBottom() - y) / rowH);
        int end = Math.min(audit.size(), start + rows + 1);
        graphics.enableScissor(contentLeft, y, contentLeft + contentWidth, adminListBottom());
        for (int i = start; i < end; i++) {
            AuctionAdminDashboardPayload.Audit entry = audit.get(i);
            int rowY = y + i * rowH - adminScroll;
            if (rowY + rowH < y || rowY > adminListBottom()) {
                continue;
            }
            graphics.fill(contentLeft, rowY, contentLeft + contentWidth - 10, rowY + rowH - 4, 0xFF000000);
            graphics.fill(contentLeft + 2, rowY + 2, contentLeft + contentWidth - 12, rowY + rowH - 6, entry.success() ? 0xFF242424 : 0xFF3A1C1C);
            graphics.drawString(font, Component.translatable("{0} by {1}", auditActionLabel(entry.action()), auditActorLabel(entry.adminName())).withStyle(ChatFormatting.BOLD), contentLeft + 10, rowY + 7, entry.success() ? 0xFFE0E0E0 : 0xFFFF7777, false);
            graphics.drawString(font, Component.literal(trimToWidth(entry.target(), contentWidth - 40)), contentLeft + 10, rowY + 21, 0xFFBDBDBD, false);
            graphics.drawString(font, Component.literal(readableDateTime(entry.createdAt())), contentLeft + contentWidth - 150, rowY + 7, 0xFF9E9E9E, false);
        }
        graphics.disableScissor();
        if (audit.isEmpty()) {
            graphics.drawString(font, Component.translatable("No admin audit entries yet."), contentLeft + 10, y + 12, 0xFFBDBDBD, false);
        }
        renderScrollBar(graphics, contentLeft + contentWidth - 6, y, adminListBottom(), adminScroll, adminContentHeight(), Math.max(1, adminListBottom() - y));
    }

    private Component auditActionLabel(String action) {
        String normalized = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "PLAYER_BAN" -> Component.translatable("Player banned");
            case "PLAYER_UNBAN" -> Component.translatable("Player unbanned");
            case "ADMIN_FORCE_CANCEL" -> Component.translatable("Admin force-cancelled auction");
            case "ADMIN_RETRY_SETTLEMENT" -> Component.translatable("Admin retried settlement");
            case "ADMIN_RELEASE_RECOVERY" -> Component.translatable("Admin released recovery item");
            case "SUSPICIOUS_BID_PATTERN" -> Component.translatable("Suspicious bid pattern");
            case "BANNED_ENTRY_ADD" -> Component.translatable("Banned item added");
            case "BANNED_ENTRY_REMOVE" -> Component.translatable("Banned item removed");
            default -> Component.literal(action == null || action.isBlank() ? "-" : action);
        };
    }

    private Component auditActorLabel(String actorName) {
        if ("UAS Audit".equals(actorName)) {
            return Component.translatable("UAS Audit");
        }
        return Component.literal(actorName == null || actorName.isBlank() ? "-" : actorName);
    }

    private MutableComponent suspicionTypeLabel(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "RAPID_BID_ESCALATION" -> Component.translatable("Rapid bid escalation");
            case "REPEATED_BIDDER_PAIR" -> Component.translatable("Repeated bidder pair");
            case "SELLER_SELF_BID" -> Component.translatable("Seller self-bid signal");
            case "REPEATED_CANCELLED_LISTINGS" -> Component.translatable("Repeated cancelled listings");
            default -> Component.translatable("Unknown suspicion signal");
        };
    }

    private Component suspicionDetail(AuctionAdminDashboardPayload.Suspicion signal) {
        String type = signal.type();
        if ("RAPID_BID_ESCALATION".equals(type)) {
            return Component.translatable(
                    "Rapid price movement: {0} bids in {1} minutes, {2} to {3}",
                    signal.evidenceCount(),
                    Math.max(1, signal.windowSeconds() / 60),
                    signal.startAmount(),
                    signal.endAmount()
            );
        }
        if ("REPEATED_BIDDER_PAIR".equals(type)) {
            return Component.translatable(
                    "Repeated outbid pair: {0} and {1}, {2} turns",
                    signal.primaryPlayerName().isBlank() ? Component.translatable("Unknown") : signal.primaryPlayerName(),
                    signal.secondaryPlayerName().isBlank() ? Component.translatable("Unknown") : signal.secondaryPlayerName(),
                    signal.evidenceCount()
            );
        }
        if ("SELLER_SELF_BID".equals(type)) {
            return Component.translatable(
                    "Seller self-bid evidence: {0} event(s) for {1}",
                    signal.evidenceCount(),
                    signal.primaryPlayerName().isBlank() ? Component.translatable("Unknown") : signal.primaryPlayerName()
            );
        }
        if ("REPEATED_CANCELLED_LISTINGS".equals(type)) {
            return Component.translatable(
                    "Repeated cancellations: {0} listings in {1} hours by {2}",
                    signal.evidenceCount(),
                    Math.max(1, signal.windowSeconds() / 3600),
                    signal.primaryPlayerName().isBlank() ? Component.translatable("Unknown") : signal.primaryPlayerName()
            );
        }
        return Component.translatable("Evidence count: {0}", signal.evidenceCount());
    }

    private void renderAdminCard(GuiGraphics graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0xFF000000);
        graphics.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF191919);
        graphics.fill(x + 2, y + 2, x + w - 2, y + 4, 0xFF555555);
    }

    private void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        if (payload.adminMode()) {
            renderAdminContent(graphics, mouseX, mouseY);
            return;
        }
        if (cards.isEmpty()) {
            int cx = panelLeft + panelWidth / 2, cy = contentTop + contentHeight / 2;
            Icon.LENS.draw(graphics, cx, cy - 15, MUTED, 2);
            boolean filtered = personalTab() ? personalFilter != 0 || !personalSearch.isBlank() : filtersActive() || !searchDraft.isBlank();
            String empty = activeTab == Tab.DASHBOARD ? "No auctions in this section"
                    : filtered ? "No matching auction listings." : "No auctions to show";
            graphics.drawCenteredString(font, Component.translatable(empty), cx, cy + 6, TEXT);
            return;
        }
        long second = System.currentTimeMillis() / 1000;
        for (MarketCard card : cards) {
            if (card.draw(graphics, font, modal == Modal.NONE ? mouseX : -1, mouseY, second)) {
                hoveredItem = card.entry().item();
            }
        }
    }

    private void renderAuctionRow(GuiGraphics graphics, AuctionEntrySummary entry, int x, int y, int w, int h, int mouseX, int mouseY) {
        graphics.fill(x, y, x + w, y + h, 0xFF2B2B2B);
        graphics.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF414141);
        int rarityColor = rarityColor(entry.rarity());
        int actionColumnW = rowActionColumnWidth(entry);
        int textX = x + 64;
        String status = isClaimed(entry) ? "CLAIMED" : entry.viewerIsHighestBidder() ? "WINNING" : entry.state();
        Component statusComponent = Component.translatable(status);
        if (compactAdminRows()) {
            int left = x + 49, room = w - 158;
            itemSlot(graphics, x + 7, y + 7, 36, rarityColor);
            renderBundlePreview(graphics, entry.contents(), x + 9, y + 9, 32, 32);
            graphics.drawString(font, trimToWidth(entry.itemName(), room), left, y + 8, titleColor(rarityColor), true);
            graphics.drawString(font, trimToWidth(entry.sellerName(), room), left, y + 21, MUTED, false);
            graphics.drawString(font, trimToWidth(currentBidText(entry), room), left, y + 34, GOLD, false);
            String summary = statusComponent.getString() + "  " + timeLeft(entry.endsAt(), entry.state());
            graphics.drawString(font, trimToWidth(summary, w - 118), x + 8, y + 51, TIME, false);
            if (modal == Modal.NONE && mouseX >= x + 7 && mouseX < x + 43 && mouseY >= y + 7 && mouseY < y + 43) {
                hoveredItem = entry.item();
            }
            return;
        }
        int statusWidth = font.width(statusComponent);
        int statusX = Math.max(textX, x + w - actionColumnW - statusWidth - 8);
        int textW = Math.max(80, statusX - textX - 8);
        graphics.fill(x + 10, y + 10, x + 54, y + 54, 0xFF1C1C1C);
        graphics.fill(x + 13, y + 13, x + 51, y + 51, 0x33000000 | (rarityColor & 0x00FFFFFF));
        renderBundlePreview(graphics, entry.contents(), x + 13, y + 13, 38, 38);

        String itemTitle = entry.bundle() ? entry.itemName() : (entry.item().getCount() > 1 ? entry.item().getCount() + "x " : "") + entry.itemName();
        graphics.drawString(font, Component.literal(trimToWidth(itemTitle, textW)), textX, y + 12, titleColor(rarityColor), true);
        graphics.drawString(font, Component.literal(Component.translatable("Seller").getString() + ": " + trimToWidth(entry.sellerName(), textW - 40)), textX, y + 28, 0xFFBDBDBD, false);
        graphics.drawString(font, Component.literal(Component.translatable("Bid").getString() + ": " + currentBidText(entry)), textX, y + 44, 0xFFFFD966, false);
        int metaY = y + 44;
        if (textW >= 230) {
            graphics.drawString(font, Component.literal(Component.translatable("Time").getString() + ": " + timeLeft(entry.endsAt(), entry.state())), textX + 108, metaY, 0xFFA5D6A7, false);
        } else {
            metaY += 12;
            graphics.drawString(font, Component.literal(Component.translatable("Time").getString() + ": " + timeLeft(entry.endsAt(), entry.state())), textX, metaY, 0xFFA5D6A7, false);
        }
        int buyoutY = metaY + 16;
        boolean hasBuyout = !isZeroMoneyLabel(entry.buyoutPrice());
        if (hasBuyout) {
            graphics.drawString(font, Component.literal(Component.translatable("Buyout").getString() + ": " + entry.buyoutPrice()), textX, buyoutY, 0xFF55FF55, false);
        }
        int descriptionY = hasBuyout ? buyoutY + 16 : buyoutY;
        if (entry.reserveActive()) {
            graphics.drawString(font, Component.literal(trimToWidth(reserveStatusText(entry), textW)), textX, descriptionY, reserveStatusColor(entry), false);
            descriptionY += 12;
        }
        if (entry.sealedBid()) {
            String sealedText = entry.sealedBidRevealed()
                    ? Component.translatable("Sealed bids revealed").getString()
                    : Component.translatable("Sealed bids hidden until close").getString();
            graphics.drawString(font, Component.literal(trimToWidth(sealedText, textW)), textX, descriptionY, entry.sealedBidRevealed() ? 0xFFBDBDBD : 0xFFE1BEE7, false);
            descriptionY += 12;
            if (!entry.sealedBidRevealed() && entry.viewerBid() != null && !entry.viewerBid().isBlank()) {
                String viewerBid = Component.translatable("Your sealed bid: {0}", entry.viewerBid()).getString();
                graphics.drawString(font, Component.literal(trimToWidth(viewerBid, textW)), textX, descriptionY, 0xFF55FF55, false);
                descriptionY += 12;
            }
        }
        if (entry.bundle()) {
            graphics.drawString(font, Component.translatable("Bundle - {0} stacks / {1} items", entry.contents().size(), entry.totalItemCount()), textX, descriptionY, 0xFF55FF55, false);
            descriptionY += 12;
        }
        String description = entry.description() == null || entry.description().isBlank() ? Component.translatable("No description").getString() : entry.description();
        for (String line : wrapText(description, textW, 1)) {
            graphics.drawString(font, Component.literal(line), textX, descriptionY, 0xFFDDDDDD, false);
            descriptionY += 12;
        }
        for (String line : itemMetadataLines(entry.item(), textW, 2)) {
            graphics.drawString(font, Component.literal(line), textX, descriptionY, 0xFF9E9E9E, false);
            descriptionY += 12;
        }

        int statusColor = isClaimed(entry) ? 0xFF9DDBA2 : entry.viewerIsHighestBidder() ? 0xFF55FF55 : 0xFFE0E0E0;
        graphics.drawString(font, statusComponent, statusX, y + 12, statusColor, false);
        if (mouseX >= x + 10 && mouseX <= x + 54 && mouseY >= y + 10 && mouseY <= y + 54) {
            if (modal == Modal.NONE) hoveredItem = entry.item();
        }
    }

    private boolean compactAdminRows() {
        return contentWidth < 430 || auctionListViewportHeight() < 142;
    }

    private int auctionRowHeight() {
        return compactAdminRows() ? 78 : 142;
    }

    private String reserveStatusText(AuctionEntrySummary entry) {
        String status = Component.translatable(entry.reserveMet() ? "Met" : "Not met").getString();
        if (entry.reservePriceVisible() && entry.reservePrice() != null && !entry.reservePrice().isBlank()) {
            return Component.translatable("Reserve: {0} ({1})", entry.reservePrice(), status).getString();
        }
        return Component.translatable("Reserve: {0}", status).getString();
    }

    private int reserveStatusColor(AuctionEntrySummary entry) {
        return entry.reserveMet() ? 0xFF55FF55 : 0xFFFFD966;
    }

    private int rowActionColumnWidth(AuctionEntrySummary entry) {
        if (contentWidth < 760) {
            return 108;
        }
        int count = adminCanForceCancel(entry) ? 2 : 1;
        if ("FAILED_SETTLEMENT".equals(normalizedState(entry))) count++;
        return count * 86 + Math.max(0, count - 1) * 6 + 36;
    }

    private void renderModal(GuiGraphics graphics, int mouseX, int mouseY) {
        int modalW = modalWidth();
        int modalH = modalHeight();
        int x = modalX(modalW);
        int y = modalY(modalH);
        graphics.fill(0, 0, width, height, 0x96000000);
        Icon icon = switch (modal) {
            case BID, BIDS -> Icon.GAVEL;
            case BUYOUT, ACCOUNT_SELECTOR -> Icon.COIN;
            case FILTER, MOD_FILTER -> Icon.FILTER;
            case ADMIN_FORCE_CANCEL, CANCEL_LISTING -> Icon.WARNING;
            case DATE_PICKER -> Icon.CALENDAR;
            case DELIVERY -> Icon.MAIL;
            case PICK_ITEMS, CONTENTS -> Icon.BOX;
            case CONFIRM_CREATE -> Icon.CHECK;
            case CREATE, RELIST -> Icon.PLUS;
            default -> Icon.LIST;
        };
        int accent = icon == Icon.WARNING ? 0xFFFF8888 : HEADING;
        int footer = modal == Modal.BID && modalH < 270 ? 36 : 42;
        dialog(graphics, x, y, modalW, modalH, footer, icon, accent);
        boolean step = modal == Modal.CREATE || modal == Modal.PICK_ITEMS;
        heading(graphics, Component.translatable(modalTitle()).getString(), x + 39, y + 14, modalW - (step ? 116 : 76) - ((modal == Modal.BIDS || modal == Modal.CREATE || modal == Modal.RELIST) ? (modalW < 375 ? 26 : 97) : 0), accent);
        if (step) {
            String progress = modal == Modal.CREATE ? "2 / 2" : "1 / 2";
            graphics.drawString(font, progress, x + modalW - 42 - font.width(progress), y + 14, GOLD, false);
        }

        if ((modal == Modal.BID || modal == Modal.BUYOUT || modal == Modal.CANCEL_LISTING || modal == Modal.ADMIN_FORCE_CANCEL)
                && mouseX >= x + 18 && mouseX < x + 68 && mouseY >= y + 44 && mouseY < y + (modalH < 270 && modal == Modal.BID ? 76 : 98)) {
            hoveredItem = selectedAuction.item();
        }
        if (modal == Modal.MARKET) {
            tools.draw(graphics, mouseX, mouseY);
        } else if (modal == Modal.ADMIN_PLAYER) {
            renderPlayerDetails(graphics, x, y, modalW, modalH);
        } else if (modal == Modal.BID && selectedAuction != null) {
            renderBidModal(graphics, x, y, modalW, modalH);
        } else if (modal == Modal.BUYOUT || modal == Modal.CANCEL_LISTING) {
            renderReview(graphics, x, y, modalW, modalH);
        } else if (modal == Modal.PICK_ITEMS) {
            renderPicker(graphics, x, y, modalW, mouseX, mouseY);
        } else if (modal == Modal.CREATE || modal == Modal.RELIST) {
            renderListingForm(graphics, x, y, modalW, modalH, mouseX, mouseY);
        } else if (modal == Modal.CONFIRM_CREATE) {
            renderConfirmCreateModal(graphics, x, y, modalW, modalH, mouseX, mouseY);
        } else if (modal == Modal.DATE_PICKER) {
            renderDatePickerModal(graphics, x, y, modalW, modalH);
        } else if (modal == Modal.BIDS && selectedAuction != null) {
            renderBidsModal(graphics, x, y, modalW, modalH, mouseX, mouseY);
        } else if (modal == Modal.DELIVERY) {
            int top = modalBodyTop(y), bottom = modalBodyBottom(y, modalH);
            graphics.enableScissor(x + 10, top, x + modalW - 10, bottom);
            int rowY = top + 4 - deliveryScroll;
            for (AuctionDeliverySummary delivery : payload.deliveries()) {
                if (rowY >= bottom) break;
                if (rowY + 24 <= top) { rowY += 34; continue; }
                inset(graphics, x + 15, rowY - 4, modalW - 30, 30);
                int itemAccent = rarityColor(delivery.item().getRarity().name());
                thumbnail(graphics, delivery.item(), delivery.contents(), x + 18, rowY - 1, 24, itemAccent);
                if (mouseX >= x + 18 && mouseX < x + 42 && mouseY >= rowY - 1 && mouseY < rowY + 23 && inModalBody(mouseY)) {
                    hoveredItem = delivery.item();
                }
                String title = delivery.bundle()
                        ? Component.translatable("Bundle - {0} stacks / {1} items", delivery.contents().size(), delivery.totalItemCount()).getString()
                        : delivery.item().getCount() + "x " + delivery.item().getHoverName().getString();
                heading(graphics, title, x + 48, rowY + 1, modalW - 160, titleColor(itemAccent));
                graphics.drawString(font, Component.literal(trimToWidth(net.austizz.ultimate_auction_system.i18n.UasTranslations.literal(delivery.reason()).getString(), modalW - 160)), x + 48, rowY + 12, MUTED, false);
                rowY += 34;
            }
            if (payload.deliveries().isEmpty()) {
                inset(graphics, x + 15, top, modalW - 30, 50);
                Icon.MAIL.draw(graphics, x + modalW / 2, top + 15, GOLD);
                graphics.drawCenteredString(font, Component.translatable("No delivery items"), x + modalW / 2, top + 29, MUTED);
            }
            graphics.disableScissor();
            renderScrollBar(graphics, x + modalW - 12, top, bottom, deliveryScroll, payload.deliveries().size() * 34, bottom - top);
        } else if (modal == Modal.FILTER) {
            renderFilterModal(graphics, x, y, modalW, modalH);
        } else if (modal == Modal.MOD_FILTER) {
            renderModFilterModal(graphics, x, y, modalW, modalH);
        } else if (modal == Modal.CONTENTS && selectedAuction != null) {
            renderContentsModal(graphics, x, y, modalW, modalH, mouseX, mouseY);
        } else if (modal == Modal.ACCOUNT_SELECTOR) {
            renderAccountSelectorModal(graphics, x, y, modalW, modalH, mouseX, mouseY);
        } else if (modal == Modal.ADMIN_FORCE_CANCEL && selectedAuction != null) {
            renderAdminForceCancelModal(graphics, x, y, modalW);
        }
    }

    private void renderAdminForceCancelModal(GuiGraphics graphics, int x, int y, int modalW) {
        renderListingSummary(graphics, x + 20, y + 42, modalW - 40, 58);
        String refundLine = Component.translatable("Force-cancel refunds the current highest bidder before changing auction state.").getString();
        String recoveryLine = Component.translatable("Return sends contents back to the seller; recovery stores them for admin release.").getString();
        int row = y + 141;
        for (String line : wrapText(refundLine, modalW - 40, 2)) {
            graphics.drawString(font, line, x + 20, row, GOLD, false);
            row += 11;
        }
        for (String line : wrapText(recoveryLine, modalW - 40, 2)) {
            graphics.drawString(font, line, x + 20, row, TEXT, false);
            row += 11;
        }
    }

    private void heading(GuiGraphics g, String title, int x, int y, int width, int color) {
        Component bold = Component.literal(title).withStyle(ChatFormatting.BOLD);
        if (font.width(bold) <= width) g.drawString(font, bold, x, y, color, true);
        else g.drawString(font, trimToWidth(title, width), x, y, color, false);
    }

    // Keep every digit of a price visible, including in compact dialogs.
    private void amount(GuiGraphics g, String value, int x, int y, int width, int color) {
        Component label = Component.literal(value).withStyle(ChatFormatting.BOLD);
        if (font.width(label) > width) label = Component.literal(value);
        float scale = Math.min(1F, (float) width / Math.max(1, font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, 1, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    private void thumbnail(GuiGraphics g, ItemStack stack, List<ItemStack> contents, int x, int y, int size, int accent) {
        itemSlot(g, x, y, size, accent);
        if (stack.isEmpty()) {
            Icon.PLUS.draw(g, x + size / 2, y + size / 2, MUTED);
        } else if (contents.size() > 1 && size >= 36) {
            renderBundlePreview(g, contents, x + 1, y + 1, size - 2, size - 2);
        } else {
            int scale = Math.max(1, (size - 4) / 16);
            g.pose().pushPose();
            g.pose().translate(x + size / 2 - 8 * scale, y + size / 2 - 8 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        }
    }

    private void renderListingSummary(GuiGraphics g, int x, int y, int w, int h) {
        int accent = rarityColor(selectedAuction.rarity());
        int size = Math.min(56, h - 8);
        int cy = y + h / 2;
        inset(g, x, y, w, h);
        thumbnail(g, selectedAuction.item(), selectedAuction.contents(), x + 4, cy - size / 2, size, accent);
        int tx = x + size + 12;
        int priceX = x + w - Math.min(126, w / 3);
        int textW = priceX - tx - 5;
        String title = selectedAuction.itemName();
        if (!selectedAuction.bundle() && selectedAuction.item().getCount() > 1) title = selectedAuction.item().getCount() + "x " + title;
        int ty = cy - (h < 43 ? 11 : 18);
        heading(g, title, tx, ty, textW, titleColor(accent));
        String seller = Component.translatable("Seller").getString() + "  " + selectedAuction.sellerName();
        g.drawString(font, trimToWidth(seller, textW), tx, ty + 13, MUTED, false);
        if (h >= 43) {
            Icon.CLOCK.draw(g, tx + 4, ty + 31, TIME);
            g.drawString(font, trimToWidth(timeLeft(selectedAuction.endsAt(), selectedAuction.state()), textW - 14), tx + 13, ty + 27, TIME, false);
        }
        g.fill(priceX, y + 6, priceX + 1, y + h - 6, LINE);
        int space = x + w - priceX - 14;
        boolean opening = selectedAuction.bidCount() == 0 || selectedAuction.sealedBid() && !selectedAuction.sealedBidRevealed();
        String key = opening ? "Starting Bid" : "Current Bid";
        String value = opening ? selectedAuction.startingBid() : currentBidText(selectedAuction);
        g.drawString(font, trimToWidth(Component.translatable(key).getString(), space), priceX + 8, cy - 11, MUTED, false);
        amount(g, value, priceX + 8, cy + 3, space, GOLD);
    }

    private void addReviewActions(int x, int y, int w, int h) {
        boolean buying = modal == Modal.BUYOUT;
        int primary = Math.min(w - 118, Math.max((w - 36) / 2,
                font.width(Component.translatable(buying ? "Confirm buyout" : "Cancel Auction").withStyle(ChatFormatting.BOLD)) + 16));
        addAuctionButton(x + 14, y + h - 34, w - 36 - primary, 24, "Back", AuctionButton.Style.GRAY, b -> closeModal());
        if (buying) {
            addAuctionButton(x + w - 84, y + 123, 64, 20, "Change", AuctionButton.Style.GRAY,
                    b -> openAccountSelector()).active = !accountOptions().isEmpty();
        }
        if (buying && (!selectedAccount().present() || selectedAccount().frozen()
                || moneyDraft(selectedAccount().balance()).compareTo(moneyDraft(selectedAuction.buyoutPrice())) < 0)) {
            addAuctionButton(x + w - 14 - primary, y + h - 34, primary, 24, "Refresh",
                    AuctionButton.Style.GRAY, b -> refreshFromServer());
            return;
        }
        AuctionButton submit = addAuctionButton(x + w - 14 - primary, y + h - 34, primary, 24,
                buying ? "Confirm buyout" : "Cancel Auction", buying ? AuctionButton.Style.GREEN : AuctionButton.Style.RED,
                b -> sendAuctionAction(buying ? "BUYOUT" : "CANCEL", selectedAuction, "", null));
        submit.active = buying ? selectedAuction.canBuyout() : selectedAuction.canCancel();
    }

    private void renderReview(GuiGraphics g, int x, int y, int w, int h) {
        int left = x + 14, span = w - 28;
        renderListingSummary(g, left, y + 42, span, 62);
        if (modal == Modal.CANCEL_LISTING) {
            Icon.WARNING.draw(g, left + 10, y + 135, GOLD);
            List<String> lines = wrapText(Component.translatable("Cancellation fee {0}", UasMoneyFormatter.exact(moneyDraft(selectedAuction.startingBid()).multiply(BigDecimal.valueOf(payload.rules().cancellationFee())).setScale(2, RoundingMode.HALF_UP))).getString(), span - 30, 3);
            int lineY = y + 137 - lines.size() * 6;
            for (String line : lines) {
                g.drawString(font, line, left + 24, lineY, GOLD, false);
                lineY += 12;
            }
            return;
        }
        BigDecimal price = moneyDraft(selectedAuction.buyoutPrice());
        paymentPanel(g, left, y + 111, span, 44, price);
        AuctionAccountSummary account = selectedAccount();
        BigDecimal missing = price.subtract(moneyDraft(account.balance()));
        Component status = !account.present() ? Component.translatable("UBS account unavailable.")
                : account.frozen() ? Component.translatable("UBS account is frozen.")
                : missing.signum() > 0 ? Component.translatable("Insufficient funds by {0}.", UasMoneyFormatter.exact(missing))
                : Component.translatable("Buy now for {0}", selectedAuction.buyoutPrice());
        int color = account.present() && !account.frozen() && missing.signum() <= 0 ? GREEN : RED;
        Icon.COIN.draw(g, left + 9, y + (h + 104) / 2 + 4, color);
        amount(g, status.getString(), left + 21, y + (h + 104) / 2, span - 26, color);
    }

    private void paymentPanel(GuiGraphics g, int x, int y, int w, int h, BigDecimal cost) {
        inset(g, x, y, w, h);
        AuctionAccountSummary account = selectedAccount();
        int column = (w - 78) / 2, second = x + 7 + column;
        int ty = y + h / 2 - 10;
        g.fill(second - 5, y + 5, second - 4, y + h - 5, LINE);
        String accountName = accountLabel(account);
        if (font.width(accountName) > column - 8 && account.accountId() != null) accountName = account.accountId().toString().substring(0, 8);
        g.drawString(font, trimToWidth(accountName, column - 8), x + 7, ty, MUTED, false);
        amount(g, account.balance(), x + 7, ty + 12, column - 9, account.frozen() ? RED : GREEN);
        BigDecimal remaining = moneyDraft(account.balance()).subtract(cost);
        String caption = Component.translatable(modal == Modal.BUYOUT ? "After purchase" : "After bid").getString();
        g.drawString(font, trimToWidth(caption, column - 6), second, ty, MUTED, false);
        String after = UasMoneyFormatter.exact(remaining);
        amount(g, after, second, ty + 12, column - 6, remaining.signum() < 0 ? RED : TEXT);
    }

    private void renderBidModal(GuiGraphics g, int x, int y, int modalW, int modalH) {
        BidLayout layout = BidLayout.fit(y, modalH);
        int left = x + 14, right = x + modalW - 14, span = right - left;
        int top = layout.account(), bottom = layout.input() - 17;
        renderListingSummary(g, left, layout.top(), span, top - layout.top() - 4);
        paymentPanel(g, left, top, span, bottom - top, moneyDraft(bidDraft));
        g.drawString(font, Component.translatable("Your Bid"), left, layout.input() - 12, TEXT, false);
        String min = Component.translatable("Minimum").getString() + "  " + UasMoneyFormatter.exact(moneyDraft(nextBidValue(selectedAuction)));
        if (!selectedAuction.sealedBid() && payload.rules().window() > 0) {
            var rules = payload.rules();
            Component late = Component.translatable("Last {0}s • +{1}s up to {2} times", rules.window(), rules.extension(), rules.maxExtensions());
            int start = left + font.width(Component.translatable("Your Bid")) + 9;
            g.drawString(font, trimToWidth(late.getString(), right - font.width(min) - start - 8), start, layout.input() - 12, MUTED, false);
        }
        if (selectedAuction.sealedBid() && !selectedAuction.viewerBid().isBlank()) {
            String previous = Component.translatable("Your sealed bid: {0}", selectedAuction.viewerBid()).getString();
            int room = span - font.width(min) - font.width(Component.translatable("Your Bid")) - 16;
            if (room > 40) g.drawString(font, trimToWidth(previous, room), left + font.width(Component.translatable("Your Bid")) + 8, layout.input() - 12, MUTED, false);
        }
        g.drawString(font, min, right - font.width(min), layout.input() - 12, GOLD, false);
        int statusTop = layout.quick() + layout.controlH() + 4;
        List<String> lines = wrapText(bidReviewStatus(), span, 2);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), left, statusTop + i * 10, bidReviewStatusColor(), false);
        }
    }

    private void renderAccountSelectorModal(GuiGraphics graphics, int x, int y, int modalW, int modalH, int mx, int my) {
        List<AuctionAccountSummary> accounts = accountOptions();
        int listTop = modalBodyTop(y);
        int listBottom = modalBodyBottom(y, modalH);
        graphics.fill(x + 18, listTop, x + modalW - 18, listBottom, INK);
        graphics.fill(x + 20, listTop + 2, x + modalW - 20, listBottom - 2, CARD);
        if (accounts.isEmpty()) {
            graphics.drawString(font, Component.translatable("No UBS account"), x + 28, listTop + 18, RED, false);
            return;
        }
        graphics.enableScissor(x + 20, listTop + 2, x + modalW - 20, listBottom - 2);
        int rowH = 52;
        int rowY = listTop + 4 - accountScroll;
        for (AuctionAccountSummary account : accounts) {
            boolean selected = account.accountId().equals(selectedAccountId);
            boolean hot = !account.frozen() && mx >= x + 24 && mx < x + modalW - 24
                    && my >= rowY && my < rowY + rowH - 4 && my >= listTop && my < listBottom;
            int color = account.frozen() ? RED : selected ? GREEN : GOLD;
            graphics.fill(x + 24, rowY, x + modalW - 24, rowY + rowH - 4, hot ? TEXT : INK);
            graphics.fill(x + 25, rowY + 1, x + modalW - 25, rowY + rowH - 5, selected ? 0xFF203D23 : hot ? HEADER : PANEL);
            Icon state = account.frozen() ? Icon.LOCK : selected ? Icon.CHECK : Icon.COIN;
            state.draw(graphics, x + 38, rowY + 22, color);
            String balance = account.balance();
            int amountX = x + modalW - 34 - font.width(balance);
            heading(graphics, accountLabel(account), x + 53, rowY + 10, amountX - x - 60, TEXT);
            graphics.drawString(font, balance, amountX, rowY + 10, color, false);
            graphics.drawString(font, trimToWidth(accountDetailLine(account), modalW - 85), x + 53, rowY + 26, MUTED, false);
            rowY += rowH;
        }
        graphics.disableScissor();
        renderScrollBar(graphics, x + modalW - 14, listTop + 2, listBottom - 2, accountScroll, accountContentHeight(), Math.max(1, listBottom - listTop - 4));
    }

    private void addDetailActions(int x, int y, int w, int h) {
        AuctionEntrySummary entry = selectedAuction;
        if (entry == null) return;
        List<RowAction> actions = new ArrayList<>();
        if (!payload.adminMode()) {
            if (entry.bundle()) actions.add(new RowAction("Contents", AuctionButton.Style.GRAY, b -> openContents(entry)));
            if (entry.canBuyout()) actions.add(new RowAction("Buyout", AuctionButton.Style.GRAY, b -> {
                modal = Modal.BUYOUT;
                rebuildWidgets();
            }));
            if (canRelist(entry)) actions.add(new RowAction("Relist", AuctionButton.Style.GRAY, b -> openRelist(entry)));
            if (entry.canClaim() && !isClaimed(entry)) actions.add(new RowAction("Claim", AuctionButton.Style.GREEN, b -> sendAuctionAction("CLAIM", entry, "", null)));
            if (entry.canBid()) actions.add(new RowAction(bidActionLabel(entry), AuctionButton.Style.GREEN, b -> openBid(entry)));
        }
        if (entry.canCancel()) actions.add(new RowAction("Cancel Auction", AuctionButton.Style.RED, b -> {
            modal = Modal.CANCEL_LISTING;
            rebuildWidgets();
        }));
        if (actions.isEmpty()) actions.add(new RowAction("Close", AuctionButton.Style.GRAY, b -> closeModal()));
        int width = Math.min(163, (w - 22) / actions.size() - 6);
        int start = x + w - 8 - (width + 6) * actions.size();
        for (RowAction action : actions) {
            addAuctionButton(start, y + h - 34, width, 23, action.label(), action.style(), action.onPress());
            start += width + 6;
        }
    }

    private int detailTop(int y, int h) {
        return y + (h < 270 ? 91 : 108);
    }

    private List<Component> details(int width) {
        List<Component> lines = new ArrayList<>();
        AuctionEntrySummary entry = selectedAuction;
        if (entry.bundle()) lines.add(Component.translatable("Bundle - {0} stacks / {1} items", entry.contents().size(), entry.totalItemCount()));
        if (entry.reserveActive()) lines.add(Component.literal(reserveStatusText(entry)).withColor(reserveStatusColor(entry)));
        if (entry.sealedBid()) {
            if (entry.sealedBidRevealed()) lines.add(Component.translatable("Sealed bids revealed").withColor(0xE1BEE7));
            if (!entry.sealedBidRevealed() && !entry.viewerBid().isBlank()) {
                lines.add(Component.translatable("Your sealed bid: {0}", entry.viewerBid()).withColor(0x55FF55));
            }
        }
        if (entry.description() != null && !entry.description().isBlank()) {
            for (String line : wrapText(entry.description(), width, Integer.MAX_VALUE)) lines.add(Component.literal(line));
        }
        return lines;
    }

    private void renderBidsModal(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        int left = x + 14, right = x + w - 14;
        int top = detailTop(y, h), bottom = y + h - 42;
        renderListingSummary(g, left, y + 42, right - left, top - y - 47);
        if (mx >= left && mx < left + 50 && my >= y + 42 && my < top) hoveredItem = selectedAuction.item();
        boolean hidden = selectedAuction.sealedBid() && !selectedAuction.sealedBidRevealed();
        List<AuctionBidSummary> bids = hidden ? List.of() : acceptedBids(selectedAuction);
        boolean buyout = !isZeroMoneyLabel(selectedAuction.buyoutPrice());
        if (buyout) {
            String label = Component.translatable("Buyout for {0}", selectedAuction.buyoutPrice()).getString();
            Icon.COIN.draw(g, left + 5, top + 4, GREEN);
            heading(g, label, left + 15, top, w - 48, GREEN);
            top += 16;
        }
        g.enableScissor(left, top, right, bottom);
        int cursor = top + 2 - bidsScroll;
        for (Component line : detailLines) {
            g.drawString(font, line, left, cursor, MUTED, false);
            cursor += 12;
        }
        int count = hidden ? selectedAuction.bidCount() : bids.size();
        Component title = Component.translatable(hidden ? "Sealed Bids" : "Bid History").append(" (" + count + ")");
        Component bold = title.copy().withStyle(ChatFormatting.BOLD);
        g.drawString(font, bold, left, cursor + 5, GOLD, false);
        g.fill(left + font.width(bold) + 8, cursor + 9, right - 5, cursor + 10, LINE);
        cursor += 21;
        if (bids.isEmpty()) {
            Component empty = Component.translatable(hidden ? "Sealed bids are hidden until this auction ends." : "No bids yet");
            inset(g, left, cursor, w - 32, 30);
            (hidden ? Icon.LOCK : Icon.GAVEL).draw(g, left + 14, cursor + 15, GOLD);
            List<String> lines = wrapText(empty.getString(), w - 66, 2);
            int lineY = cursor + (lines.size() == 1 ? 11 : 5);
            for (String line : lines) {
                g.drawString(font, line, left + 26, lineY, MUTED, false);
                lineY += 11;
            }
        }
        for (int i = Math.max(0, (top - cursor) / 28); i < bids.size(); i++) {
            int row = cursor + i * 28;
            if (row >= bottom) break;
            AuctionBidSummary bid = bids.get(i);
            g.fill(left, row, right - 5, row + 26, i == 0 ? 0xFF1E3923 : i % 2 == 0 ? 0xFF2C2C2C : CARD);
            g.fill(left, row, left + 2, row + 26, i == 0 ? GREEN : LINE);
            if (i == 0) Icon.SAVED.draw(g, left + 15, row + 13, GOLD);
            else g.drawCenteredString(font, Integer.toString(i + 1), left + 15, row + 9, MUTED);
            g.drawString(font, trimToWidth(bid.bidderName(), (w - 78) / 2), left + 30, row + 4, i == 0 ? GREEN : TEXT, false);
            g.drawString(font, timeAgo(bid.timestamp()), left + 30, row + 15, MUTED, false);
            g.drawString(font, bid.amount(), right - 13 - font.width(bid.amount()), row + (i == 0 ? 4 : 9), GOLD, false);
            if (i == 0) {
                Component winning = Component.translatable("Winning Bid");
                g.drawString(font, winning, right - 13 - font.width(winning), row + 15, GREEN, false);
            }
        }
        g.disableScissor();
        renderScrollBar(g, right, top, bottom, bidsScroll, bidsContentHeight(), bottom - top);
    }

    private record ContentRow(ItemStack stack, List<String> lines, int height, int accent) {}
    private final List<ContentRow> contentRows = new ArrayList<>();
    private AuctionEntrySummary preparedContents;
    private int contentsHeight;
    private int contentsWidth;
    private int contentsCount;

    private void prepareContents(int w) {
        if (preparedContents == selectedAuction && contentsWidth == w) return;
        preparedContents = selectedAuction;
        contentsWidth = w;
        contentRows.clear();
        contentsHeight = contentsCount = 0;
        for (ItemStack stack : selectedAuction.contents()) {
            List<String> lines = fullItemMetadataLines(stack, w - 92);
            int h = Math.max(46, 31 + lines.size() * 11);
            contentRows.add(new ContentRow(stack, lines, h, rarityColor(stack.getRarity().name())));
            contentsHeight += h;
            contentsCount += stack.getCount();
        }
    }

    private void renderContentsModal(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        int left = x + 16, right = x + w - 16;
        int top = y + 78, bottom = y + h - 46;
        heading(g, selectedAuction.itemName(), left, y + 44, w - 32, GOLD);
        g.drawString(font, Component.translatable("{0} stacks / {1} items", contentRows.size(), contentsCount), left, y + 59, GREEN, false);
        if (contentRows.isEmpty()) g.drawString(font, Component.translatable("No contents to show"), left, top + 8, MUTED, false);
        g.enableScissor(left, top, right, bottom);
        int row = top - contentsScroll;
        for (ContentRow entry : contentRows) {
            if (row >= bottom) break;
            int next = row + entry.height();
            if (next > top) {
                ItemStack stack = entry.stack();
                boolean hot = mx >= left && mx < right && my >= top && my < bottom && my >= row && my < next - 3;
                inset(g, left, row, right - left, entry.height() - 3);
                if (hot) {
                    hoveredItem = stack;
                    g.fill(left + 1, row + 1, right - 1, next - 4, PANEL);
                }
                thumbnail(g, stack, List.of(), left + 4, row + 3, 36, entry.accent());
                int ty = row + (entry.lines().isEmpty() ? 17 : 8);
                heading(g, stack.getHoverName().getString(), left + 48, ty, w - 126, titleColor(entry.accent()));
                String count = stack.getCount() + "x";
                g.drawString(font, count, right - 9 - font.width(count), ty, GOLD, false);
                ty += 14;
                for (String line : entry.lines()) {
                    if (ty >= bottom) break;
                    if (ty + 10 > top) g.drawString(font, line, left + 48, ty, MUTED, false);
                    ty += 11;
                }
            }
            row = next;
        }
        g.disableScissor();
        renderScrollBar(g, x + w - 11, top, bottom, contentsScroll, contentsHeight, bottom - top);
    }

    private void renderPicker(GuiGraphics g, int x, int y, int w, int mx, int my) {
        List<ItemStack> stacks = selectedInventoryStacks();
        String count = stacks.size() + " / " + AuctionItem.MAX_BUNDLE_CONTENTS;
        heading(g, Component.translatable("Select Item from Inventory").getString(), x + 16, y + 46, w - 84, TEXT);
        g.drawString(font, count, x + w - 16 - font.width(count), y + 46, stacks.isEmpty() ? MUTED : GREEN, false);
        inset(g, inventoryGridLeft - 4, inventoryGridTop - 4, 204, 94);
        renderInventoryGrid(g, mx, my);
        int px = x + 228, pw = w - 244;
        inset(g, px, y + 63, pw, 94);
        ItemStack first = stacks.isEmpty() ? ItemStack.EMPTY : stacks.getFirst();
        int accent = first.isEmpty() ? LINE : rarityColor(first.getRarity().name());
        int size = Math.min(54, pw - 8);
        thumbnail(g, first, stacks, px + (pw - size) / 2, y + (pw < 110 ? (94 - size) / 2 + 63 : 68), size, accent);
        if (!first.isEmpty() && Math.abs(mx - px - pw / 2) <= size / 2 && my >= y + 68 && my < y + 68 + size) hoveredItem = first;
        if (pw >= 110) {
            String title = stacks.isEmpty() ? Component.translatable("No item selected").getString() : generatedSelectedBundleTitle();
            g.drawCenteredString(font, trimToWidth(title, pw - 10), px + pw / 2, y + 129, first.isEmpty() ? MUTED : titleColor(accent));
            if (!stacks.isEmpty()) {
                String totals = stacks.size() == 1 ? Component.translatable("{0}x Inventory Slot {1}", first.getCount(), selectedInventorySlot + 1).getString()
                        : Component.translatable("{0} stacks, {1} items", stacks.size(), stacks.stream().mapToInt(ItemStack::getCount).sum()).getString();
                g.drawCenteredString(font, trimToWidth(totals, pw - 10), px + pw / 2, y + 142, GREEN);
            }
        }
        String hint = Component.translatable("Select up to {0} stacks to sell together.", AuctionItem.MAX_BUNDLE_CONTENTS).getString();
        if (pw < 110 && !stacks.isEmpty()) hint = generatedSelectedBundleTitle();
        g.drawString(font, trimToWidth(hint, w - 32), x + 16, y + 166, MUTED, false);
    }

    private void renderListingForm(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        ListingFormLayout form = listingLayout(x, y, w);
        int top = modalBodyTop(y), bottom = modalBodyBottom(y, h);
        int left = form.left(), row = form.top();
        boolean relist = modal == Modal.RELIST;
        List<ItemStack> stacks = relist ? selectedAuction.contents() : selectedInventoryStacks();
        ItemStack first = relist ? selectedAuction.item() : stacks.isEmpty() ? ItemStack.EMPTY : stacks.getFirst();
        int accent = rarityColor(first.getRarity().name());
        g.enableScissor(x + 6, top, x + w - 6, bottom);
        if (form.narrow()) {
            inset(g, left, row, form.span(), 22);
            g.renderItem(first, left + 4, row + 3);
            heading(g, relist ? selectedAuction.itemName() : selectedBundlePreviewTitle(), left + 26, row + 7, form.span() - 32, titleColor(accent));
        } else {
            inset(g, left, row, form.span(), 42);
            thumbnail(g, first, stacks, left + 3, row + 3, 36, accent);
            if (my >= top && my < bottom && mx >= left && mx < left + 42 && my >= row && my < row + 42) hoveredItem = first;
            String title = relist ? selectedAuction.itemName() : selectedBundlePreviewTitle();
            heading(g, title, left + 46, row + 10, form.span() - 54, titleColor(accent));
            String source = stacks.size() > 1
                    ? Component.translatable("{0} stacks, {1} items", stacks.size(), stacks.stream().mapToInt(ItemStack::getCount).sum()).getString()
                    : relist ? Component.translatable("Reuses the expired unsold item.").getString()
                    : Component.translatable("{0}x Inventory Slot {1}", first.getCount(), selectedInventorySlot + 1).getString();
            g.drawString(font, trimToWidth(source, form.span() - 54), left + 46, row + 24, MUTED, false);
        }
        if (form.bundle()) drawCreateHelpLabel(g, "Bundle Title", left, form.titleY() - 12, form.span(), mx, my, top, bottom, "Help: Bundle Title", "Help: Bundle Title Body");
        drawCreateHelpLabel(g, form.narrow() ? "Opening" : "Starting Bid", form.priceX(0), form.priceY() - 12, form.priceWidth(), mx, my, top, bottom, "Help: Starting Bid", "Help: Starting Bid Body");
        drawCreateHelpLabel(g, "Buyout", form.priceX(1), form.priceY() - 12, form.priceWidth(), mx, my, top, bottom, "Help: Buyout", "Help: Buyout Body");
        drawCreateHelpLabel(g, form.narrow() ? "Reserve limit" : "Reserve", form.priceX(2), form.priceY() - 12, form.priceWidth(), mx, my, top, bottom, "Help: Reserve", "Help: Reserve Body");
        drawCreateHelpLabel(g, "Auction Format", left, form.optionsY() - 12, form.half(), mx, my, top, bottom, "Help: Auction Format", "Help: Auction Format Body");
        drawCreateHelpLabel(g, "Auction End Date & Time", form.dateX(), form.optionsY() - 12, form.half(), mx, my, top, bottom, "Help: End Date", "Help: End Date Body");
        drawCreateHelpLabel(g, "Description", left, form.descriptionY() - 12, form.span(), mx, my, top, bottom, "Help: Description", "Help: Description Body");
        String count = descriptionDraft.length() + " / " + AuctionActionPayload.MAX_DESCRIPTION_LENGTH;
        g.drawString(font, count, left + form.span() - font.width(count), form.descriptionY() - 12, MUTED, false);
        g.disableScissor();
        renderScrollBar(g, x + w - 11, top, bottom, createScroll, form.contentHeight(), bottom - top);
        renderListingFee(g, x, y + h, w, UasMoneyFormatter.exact(listingFeePreview()), mx, my);
    }

    private void renderListingFee(GuiGraphics g, int x, int base, int w, String fee, int mx, int my) {
        int top = base - 81;
        inset(g, x + 16, top, w - 32, 36);
        if (modal != Modal.CONFIRM_CREATE && priceError != null) {
            Icon.WARNING.draw(g, x + 29, top + 18, RED);
            List<String> lines = wrapText(Component.translatable(priceError).getString(), w - 144, 3);
            int lineY = top + 19 - lines.size() * 5;
            for (String line : lines) {
                g.drawString(font, line, x + 42, lineY, 0xFFFF9999, false);
                lineY += 10;
            }
            return;
        }
        Icon.COIN.draw(g, x + 29, top + 18, GOLD);
        String rate = modal == Modal.CONFIRM_CREATE ? "" : " (" + listingFeeRateLabel() + "%)";
        String label = Component.translatable("Listing Fee").getString() + rate + "  " + fee;
        amount(g, label, x + 42, top + 7, w - 144, GOLD);
        g.drawString(font, trimToWidth(accountSelectorButtonLabel(), w - 144), x + 42, top + 21, selectedAccount().frozen() ? RED : MUTED, false);
        registerCreateHelpZone(x + 16, top, w - 116, 36, mx, my, top, top + 36, "Help: Listing Fee", "Help: Listing Fee Body");
    }

    private void drawCreateHelpLabel(GuiGraphics graphics, String key, int x, int y, int maxWidth, int mouseX, int mouseY, int bodyTop, int bodyBottom, String helpTitleKey, String helpBodyKey) {
        if (y < bodyTop || y + font.lineHeight > bodyBottom) return;
        int labelWidth = Math.max(24, maxWidth);
        String label = trimToWidth(Component.translatable(key).getString(), labelWidth - 12);
        graphics.drawString(font, label, x, y, TEXT, false);
        graphics.drawString(font, "?", x + font.width(label) + 4, y, GOLD, false);
        registerCreateHelpZone(x, y - 2, Math.min(maxWidth, font.width(label) + 12), 14, mouseX, mouseY, bodyTop, bodyBottom, helpTitleKey, helpBodyKey);

    }

    private void registerCreateHelpZone(int x, int y, int width, int height, int mouseX, int mouseY, int bodyTop, int bodyBottom, String titleKey, String bodyKey) {
        if (width <= 0 || height <= 0 || y + height <= bodyTop || y >= bodyBottom) {
            return;
        }
        int visibleTop = Math.max(y, bodyTop);
        int visibleBottom = Math.min(y + height, bodyBottom);
        if (mouseX >= x && mouseX < x + width && mouseY >= visibleTop && mouseY < visibleBottom) {
            hoveredCreateHelpTitleKey = titleKey;
            hoveredCreateHelpBodyKey = bodyKey;
        }
    }

    private void clearCreateHelpHover() {
        hoveredCreateHelpTitleKey = "";
        hoveredCreateHelpBodyKey = "";
    }

    private void renderCreateHelpTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if ((modal != Modal.CREATE && modal != Modal.RELIST && modal != Modal.CONFIRM_CREATE) || hoveredCreateHelpTitleKey.isBlank() || hoveredCreateHelpBodyKey.isBlank()) {
            return;
        }
        String title = Component.translatable(hoveredCreateHelpTitleKey).getString();
        String body = Component.translatable(hoveredCreateHelpBodyKey).getString();
        if ("Help: Listing Fee Body".equals(hoveredCreateHelpBodyKey)) {
            String tax = BigDecimal.valueOf(payload.rules().tax()).movePointRight(2).stripTrailingZeros().toPlainString();
            body = Component.translatable("Sales tax").getString() + " " + tax + "% • " + body;
        }
        int textW = Math.min(HELP_TOOLTIP_TEXT_WIDTH, Math.max(100, width - 32));
        List<String> lines = wrapText(body, textW, 6);
        int contentW = font.width(title);
        for (String line : lines) {
            contentW = Math.max(contentW, font.width(line));
        }
        int tooltipW = Math.min(width - 12, contentW + 18);
        int tooltipH = 25 + lines.size() * 10;
        int tooltipX = clamp(mouseX + 12, 6, Math.max(6, width - tooltipW - 6));
        int tooltipY = clamp(mouseY + 12, 6, Math.max(6, height - tooltipH - 6));

        graphics.fill(tooltipX, tooltipY, tooltipX + tooltipW, tooltipY + tooltipH, INK);
        graphics.fill(tooltipX + 2, tooltipY + 2, tooltipX + tooltipW - 2, tooltipY + tooltipH - 2, CARD);
        graphics.fill(tooltipX + 2, tooltipY + 2, tooltipX + tooltipW - 2, tooltipY + 5, GOLD);
        graphics.drawString(font, Component.literal(trimToWidth(title, tooltipW - 12)).withStyle(ChatFormatting.BOLD), tooltipX + 8, tooltipY + 9, GOLD, false);
        int lineY = tooltipY + 21;
        for (String line : lines) {
            graphics.drawString(font, Component.literal(line), tooltipX + 8, lineY, TEXT, false);
            lineY += 10;
        }
    }

    private String sealedBidToggleLabel() {
        return sealedBidDraft
                ? Component.translatable("Sealed Bids: On").getString()
                : Component.translatable("Sealed Bids: Off").getString();
    }

    private void renderConfirmCreateModal(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        AuctionPendingListingSummary pending = payload.pendingListing();
        int top = y + 42, bottom = y + h - 85;
        int left = x + 16, span = w - 32, row = top - confirmationScroll;
        g.enableScissor(left, top, left + span, bottom);
        int accent = rarityColor(pending.item().getRarity().name());
        inset(g, left, row, span, 56);
        thumbnail(g, pending.item(), pending.contents(), left + 4, row + 4, 48, accent);
        if (my >= top && my < bottom && mx >= left && mx < left + 56 && my >= row && my < row + 56) hoveredItem = pending.item();
        String title = !pending.bundle() && pending.itemCount() > 1 ? pending.itemCount() + "x " + pending.itemName() : pending.itemName();
        int tx = left + 60, tw = span - 68;
        heading(g, title, tx, row + 10, tw, titleColor(accent));
        String source = pending.sourceLabel();
        if (pending.bundle()) source += "  " + Component.translatable("{0} stacks / {1} items", pending.contents().size(), pending.itemCount()).getString();
        g.drawString(font, trimToWidth(source, tw), tx, row + 24, MUTED, false);
        g.drawString(font, trimToWidth(Component.translatable("Format: {0}", auctionFormatLabel(pending.sealedBid())).getString(), tw), tx, row + 38, TEXT, false);
        int column = (span - 12) / 3;
        String none = Component.translatable("None").getString();
        renderInfoChip(g, left, row + 62, column, "Starting Bid", pending.startingBid(), GOLD);
        renderInfoChip(g, left + column + 6, row + 62, column, "Buyout", isZeroMoneyLabel(pending.buyoutPrice()) ? none : pending.buyoutPrice(), GREEN);
        renderInfoChip(g, left + 2 * column + 12, row + 62, span - 2 * column - 12, "Reserve", isZeroMoneyLabel(pending.reservePrice()) ? none : pending.reservePrice(), GOLD);
        Icon.CLOCK.draw(g, left + 5, row + 110, TIME);
        String end = Component.translatable("Ends: {0}", readableDateTime(pending.endsAt())).getString();
        String duration = Component.translatable("Duration: {0}", durationFromNow(pending.endsAt())).getString();
        g.drawString(font, trimToWidth(end, span - 18), left + 16, row + 106, TIME, false);
        if (font.width(end) + font.width(duration) + 32 <= span)
            g.drawString(font, duration, left + span - font.width(duration), row + 106, TIME, false);
        g.drawString(font, trimToWidth(Component.translatable("Confirm by: {0}", readableDateTime(pending.expiresAt())).getString(), span - 18), left + 16, row + 120, GOLD, false);
        g.fill(left, row + 135, left + span, row + 136, LINE);
        heading(g, Component.translatable("Description").getString(), left, row + 143, span, TEXT);
        int lineY = row + 157;
        for (String line : receiptDescription) {
            if (lineY >= bottom) break;
            if (lineY + 10 > top) g.drawString(font, line, left, lineY, MUTED, false);
            lineY += 12;
        }
        g.disableScissor();
        renderScrollBar(g, x + w - 11, top, bottom, confirmationScroll, confirmationHeight(), bottom - top);
        renderListingFee(g, x, y + h, w, pending.listingFee(), mx, my);
    }

    private void renderInfoChip(GuiGraphics g, int x, int y, int w, String label, String value, int color) {
        inset(g, x, y, w, 36);
        g.drawString(font, trimToWidth(Component.translatable(label).getString(), w - 12), x + 6, y + 6, MUTED, false);
        amount(g, value, x + 6, y + 21, w - 12, color);
    }

    private void renderFilterModal(GuiGraphics graphics, int x, int y, int modalW, int modalH) {
        int bodyTop = modalBodyTop(y);
        int bodyBottom = modalBodyBottom(y, modalH);
        int scroll = filterScroll;
        int labelX = x + 18;

        graphics.enableScissor(x + 6, bodyTop, x + modalW - 6, bodyBottom);
        int second = labelX + (modalW - 44) / 2 + 8;
        int base = y - scroll;
        graphics.drawString(font, Component.translatable("Categories"), labelX, base + 49, TEXT, false);
        graphics.drawString(font, Component.translatable("Mod"), second, base + 49, TEXT, false);
        graphics.drawString(font, Component.translatable("Min Price"), labelX, base + 91, TEXT, false);
        graphics.drawString(font, Component.translatable("Max Price"), second, base + 91, TEXT, false);
        graphics.drawString(font, Component.translatable("Closing Time"), labelX, base + 133, TEXT, false);
        graphics.drawString(font, Component.translatable("Sort By"), second, base + 133, TEXT, false);
        graphics.fill(labelX, base + 173, x + modalW - 18, base + 174, LINE);
        graphics.drawString(font, Component.translatable("Saved Searches"), labelX, base + 179, GOLD, false);

        List<AuctionSavedSearchPayload> savedSearches = savedSearches();
        int rowY = y + 219 - scroll;
        int rowH = 56;
        if (savedSearches.isEmpty()) {
            graphics.drawString(font, Component.translatable("No saved searches"), labelX, rowY + 10, MUTED, false);
        }
        for (AuctionSavedSearchPayload savedSearch : savedSearches) {
            int rowBottom = rowY + rowH - 4;
            if (rowBottom >= bodyTop && rowY <= bodyBottom) {
                int clampedTop = Math.max(rowY, bodyTop);
                int clampedBottom = Math.min(rowBottom, bodyBottom);
                graphics.fill(labelX, clampedTop, x + modalW - 18, clampedBottom, INK);
                graphics.fill(labelX + 2, clampedTop + 2, x + modalW - 20, clampedBottom - 2, CARD);
                int textW = Math.max(60, modalW - 62);
                graphics.drawString(font, Component.literal(trimToWidth(savedSearch.name(), textW)).withStyle(ChatFormatting.BOLD), labelX + 10, rowY + 7, 0xFFFFFFFF, false);
                graphics.drawString(font, Component.literal(trimToWidth(savedSearchDetail(savedSearch), textW)), labelX + 10, rowY + 22, MUTED, false);
            }
            rowY += rowH;
        }
        graphics.disableScissor();
        renderScrollBar(graphics, x + modalW - 12, bodyTop, bodyBottom, filterScroll, filterContentHeight(), bodyBottom - bodyTop);
    }

    private void renderModFilterModal(GuiGraphics graphics, int x, int y, int modalW, int modalH) {
        int listTop = y + 88;
        int listBottom = y + modalH - 52;
        int rowH = 32;
        List<ModOption> options = modOptions();

        graphics.fill(x + 18, listTop, x + modalW - 18, listBottom, INK);
        graphics.fill(x + 20, listTop + 2, x + modalW - 20, listBottom - 2, CARD);
        if (options.isEmpty()) {
            graphics.drawString(font, Component.translatable("No mods found"), x + 30, listTop + 18, MUTED, false);
            return;
        }

        graphics.enableScissor(x + 20, listTop + 2, x + modalW - 20, listBottom - 2);
        for (int i = 0; i < options.size(); i++) {
            ModOption option = options.get(i);
            int rowY = listTop + 2 + i * rowH - modScroll;
            if (rowY + rowH < listTop || rowY > listBottom) {
                continue;
            }
            boolean selected = option.modId().equals(pendingModId);
            int fill = selected ? SELECTED : CARD;
            int border = selected ? GREEN : INK;
            graphics.fill(x + 20, rowY, x + modalW - 20, rowY + rowH - 3, border);
            graphics.fill(x + 22, rowY + 2, x + modalW - 22, rowY + rowH - 5, fill);
            String displayName = option.modId().isBlank()
                    ? Component.translatable("All Mods").getString()
                    : option.displayName();
            Component title = Component.literal(trimToWidth(displayName, modalW - 82))
                    .withStyle(selected ? ChatFormatting.BOLD : ChatFormatting.WHITE);
            graphics.drawString(font, title, x + 30, rowY + 7, selected ? 0xFFFFFFFF : TEXT, false);
            String detail = option.modId().isBlank()
                    ? Component.translatable("All listed mods").getString()
                    : Component.translatable("{0} - {1} auctions", option.modId(), option.activeAuctionCount()).getString();
            graphics.drawString(font, Component.literal(trimToWidth(detail, modalW - 82)), x + 30, rowY + 19, selected ? 0xFFD7FFD7 : MUTED, false);
        }
        graphics.disableScissor();
        renderScrollBar(graphics, x + modalW - 14, listTop + 2, listBottom - 2, modScroll, modContentHeight(), Math.max(1, listBottom - listTop - 4));
    }

    private void renderBundlePreview(GuiGraphics graphics, List<ItemStack> contents, int x, int y, int w, int h) {
        List<ItemStack> safeContents = contents == null ? List.of() : contents.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .toList();
        if (safeContents.isEmpty()) {
            return;
        }
        int count = Math.min(4, safeContents.size());
        int left = x + Math.max(1, Math.min(6, (w - 32) / 3));
        int right = x + w - 16 - Math.max(1, Math.min(6, (w - 32) / 3));
        int top = y + Math.max(1, Math.min(6, (h - 32) / 3));
        int bottom = y + h - 16 - Math.max(1, Math.min(6, (h - 32) / 3));
        int centerX = x + (w - 16) / 2;
        int centerY = y + (h - 16) / 2;
        int[][] positions = switch (count) {
            case 1 -> new int[][]{{centerX, centerY}};
            case 2 -> new int[][]{{left, centerY}, {right, centerY}};
            case 3 -> new int[][]{{centerX, top}, {left, bottom}, {right, bottom}};
            default -> new int[][]{{left, top}, {right, top}, {left, bottom}, {right, bottom}};
        };
        for (int i = 0; i < count; i++) {
            ItemStack stack = safeContents.get(i);
            graphics.renderItem(stack, positions[i][0], positions[i][1]);
            graphics.renderItemDecorations(font, stack, positions[i][0], positions[i][1]);
        }
        int remaining = safeContents.size() - 4;
        if (remaining > 0) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 250.0F);
            int badgeX = x + w - 18;
            int badgeY = y + 2;
            graphics.fill(badgeX, badgeY, badgeX + 18, badgeY + 14, 0xFFFF3333);
            graphics.fill(badgeX + 1, badgeY + 1, badgeX + 17, badgeY + 13, 0xFF9D1010);
            graphics.drawCenteredString(font, Component.literal("+" + remaining).withStyle(ChatFormatting.BOLD), badgeX + 9, badgeY + 3, 0xFFFFFFFF);
            graphics.pose().popPose();
        }
    }

    private String selectedBundlePreviewTitle() {
        String draft = bundleTitleDraft == null ? "" : bundleTitleDraft.trim();
        return draft.isBlank() ? generatedSelectedBundleTitle() : draft;
    }

    private String generatedSelectedBundleTitle() {
        List<ItemStack> stacks = selectedInventoryStacks();
        if (stacks.isEmpty()) {
            return Component.translatable("Bundle").getString();
        }
        if (stacks.size() == 1) {
            return stacks.getFirst().getHoverName().getString();
        }
        return Component.translatable("Bundle: {0} + {1} more", stacks.getFirst().getHoverName().getString(), stacks.size() - 1).getString();
    }

    private void renderDatePickerModal(GuiGraphics graphics, int x, int y, int modalW, int modalH) {
        DatePickerLayout layout = datePickerLayout(x, y, modalW, modalH);

        if (modalH >= 270) graphics.drawString(font, Component.translatable("Duration {0} min to {1} h", payload.rules().minMinutes(), payload.rules().maxHours()), layout.calendarX(), y + 46, MUTED, false);
        graphics.drawCenteredString(font, Component.translatable("{0} {1}", Component.translatable(calendarMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ROOT)), calendarMonth.getYear()), layout.calendarX() + layout.calendarWidth() / 2, layout.monthY() + 7, 0xFFFFFFFF);

        String[] weekdays = {"Sunday initial", "Monday initial", "Tuesday initial", "Wednesday initial", "Thursday initial", "Friday initial", "Saturday initial"};
        for (int col = 0; col < weekdays.length; col++) {
            graphics.drawCenteredString(font, Component.translatable(weekdays[col]), layout.calendarX() + col * layout.cell() + (layout.cell() - 2) / 2, layout.weekdayY(), TEXT);
        }

        graphics.drawString(font, Component.translatable("Select Time").withStyle(ChatFormatting.BOLD), layout.timeX(), layout.timeY(), 0xFFFFFFFF, false);
        int panelTop = layout.timeY() + 14;
        int panelBottom = layout.timeY() + 112;
        graphics.fill(layout.timeX(), panelTop, layout.timeX() + layout.timeWidth(), panelBottom, INK);
        graphics.fill(layout.timeX() + 2, panelTop + 2, layout.timeX() + layout.timeWidth() - 2, panelBottom - 2, PANEL);

        int colonX = layout.timeX() + 10 + (layout.timeWidth() - 54) / 2;
        graphics.drawCenteredString(font, ":", colonX, layout.timeY() + 55, TEXT);
    }

    private void renderScrollBar(GuiGraphics graphics, int x, int top, int bottom, int scroll, int contentHeight, int viewportHeight) {
        if (modal == Modal.NONE && payload.adminMode() && adminSection != AdminSection.AUCTIONS && adminSection != AdminSection.MODERATION) {
            contentHeight = viewportHeight + adminContentHeight() - this.contentHeight;
        }
        scrollBar = AuctionScrollBar.of(x, top, bottom, scroll, contentHeight, viewportHeight);
        if (scrollBar == null) return;
        int thumbY = scrollBar.thumbY();
        int thumbHeight = scrollBar.thumbHeight();
        graphics.fill(x, top, x + 4, bottom, INK);
        graphics.fill(x, thumbY, x + 4, thumbY + thumbHeight, draggedBar == null ? MUTED : GOLD);
        graphics.fill(x, thumbY, x + 4, thumbY + 1, TEXT);
        if (thumbHeight >= 16) {
            int middle = thumbY + thumbHeight / 2;
            for (int i = -2; i <= 2; i += 2) graphics.fill(x, middle + i, x + 4, middle + i + 1, HEADER);
        }
    }

    private int confirmationHeight() {
        return 158 + receiptDescription.size() * 12;
    }

    private int filterContentHeight() {
        return 180 + Math.max(26, savedSearches().size() * 56);
    }

    private int modContentHeight() {
        return modOptions().size() * 32 + 4;
    }

    private int bidsContentHeight() {
        int count = selectedAuction.sealedBid() && !selectedAuction.sealedBidRevealed() ? 0 : acceptedBids(selectedAuction).size();
        return 23 + detailLines.size() * 12 + (count == 0 ? 32 : count * 28);
    }

    private int accountContentHeight() {
        return Math.max(1, accountOptions().size()) * 52 + 4;
    }

    private void clampModalScrolls() {
        int modalW = modalWidth();
        if (modal == Modal.CONFIRM_CREATE) {
            String description = payload.pendingListing().description();
            receiptDescription = wrapText(description == null || description.isBlank()
                    ? Component.translatable("No description").getString() : description, modalW - 32, Integer.MAX_VALUE);
        }
        if (modal == Modal.CONTENTS) prepareContents(modalW);
        if (modal == Modal.BIDS && selectedAuction != null) detailLines = details(modalW - 36);
        int viewport = Math.max(1, modalHeight() - 92);
        if (modal == Modal.CREATE || modal == Modal.RELIST) {
            createScroll = clamp(createScroll, 0, Math.max(0, listingLayout(0, 0, modalW).height() - modalHeight()));
        }
        filterScroll = clamp(filterScroll, 0, Math.max(0, filterContentHeight() - viewport));
        if (modal == Modal.CONFIRM_CREATE) confirmationScroll = clamp(confirmationScroll, 0, Math.max(0, confirmationHeight() - (modalHeight() - 127)));
        deliveryScroll = clamp(deliveryScroll, 0, Math.max(0, payload.deliveries().size() * 34 - viewport));
        if (modal == Modal.BIDS && selectedAuction != null) {
            int buyoutH = isZeroMoneyLabel(selectedAuction.buyoutPrice()) ? 0 : 16;
            int bidsViewport = modalHeight() - 42 - detailTop(0, modalHeight()) - buyoutH;
            bidsScroll = clamp(bidsScroll, 0, Math.max(0, bidsContentHeight() - bidsViewport));
        }
        if (modal == Modal.MOD_FILTER) {
            int modViewport = Math.max(1, modalHeight() - 144);
            modScroll = clamp(modScroll, 0, Math.max(0, modContentHeight() - modViewport));
        }
        if (modal == Modal.CONTENTS && selectedAuction != null) {
            int contentsViewport = Math.max(1, modalHeight() - 124);
            contentsScroll = clamp(contentsScroll, 0, Math.max(0, contentsHeight - contentsViewport));
        }
        if (modal == Modal.ACCOUNT_SELECTOR) {
            int accountViewport = Math.max(1, modalHeight() - 96);
            accountScroll = clamp(accountScroll, 0, Math.max(0, accountContentHeight() - accountViewport));
        }
    }

    private void setVisibleInModalBody(AbstractWidget widget, int bodyTop, int bodyBottom) {
        scrollingWidgets.add(widget);
        boolean visible = widget.getY() + widget.getHeight() > bodyTop && widget.getY() < bodyBottom;
        widget.visible = visible;
        if (!visible) {
            widget.active = false;
        }
    }

    private void setVisibleInAuctionList(AbstractWidget widget) {
        int top = auctionListTop();
        int bottom = auctionListBottom();
        boolean visible = widget.getY() >= top && widget.getY() + widget.getHeight() <= bottom;
        widget.visible = visible;
        if (!visible) {
            widget.active = false;
        }
    }

    private int auctionListTop() {
        if (payload.adminMode()) {
            return contentTop + (contentHeight < 120 ? 16 : 30);
        }
        return contentTop + 8;
    }

    private int auctionListBottom() {
        if (payload.adminMode()) {
            return adminListBottom();
        }
        return contentTop + contentHeight - 8;
    }

    private int auctionListViewportHeight() {
        return Math.max(1, auctionListBottom() - auctionListTop());
    }

    private int auctionListContentHeight() {
        return visibleEntries().size() * auctionRowHeight();
    }

    private void clampAuctionScroll() {
        auctionScroll = clamp(auctionScroll, 0, Math.max(0, auctionListContentHeight() - auctionListViewportHeight()));
    }

    private boolean inModalBody(double mouseY) {
        int modalH = modalHeight();
        int y = modalY(modalH);
        return mouseY >= modalBodyTop(y) && mouseY <= modalBodyBottom(y, modalH);
    }

    private boolean filtersActive() {
        return category != AuctionCategory.ALL
                || sort != AuctionSort.ENDING_SOON
                || maxHoursLeft > 0L
                || !minPriceDraft.isBlank()
                || !maxPriceDraft.isBlank()
                || !selectedModId.isBlank();
    }

    private AuctionAdminDashboardPayload adminDashboard() {
        return payload == null || payload.adminDashboard() == null ? AuctionAdminDashboardPayload.EMPTY : payload.adminDashboard();
    }

    private List<AuctionAdminDashboardPayload.Player> filteredAdminPlayers() {
        String search = adminSearchDraft == null ? "" : adminSearchDraft.trim().toLowerCase(Locale.ROOT);
        return adminDashboard().players().stream()
                .filter(player -> {
                    if (search.isBlank()) {
                        return true;
                    }
                    String haystack = (player.playerName() + " " + player.playerId()).toLowerCase(Locale.ROOT);
                    return haystack.contains(search);
                })
                .toList();
    }

    private List<DashboardSection> dashboardSections() {
        long second = System.currentTimeMillis() / 1000;
        if (cachedDashboard != null && second == dashboardSecond) return cachedDashboard;
        dashboardSecond = second;
        List<AuctionEntrySummary> entries = payload == null || payload.dashboardListings() == null ? List.of() : payload.dashboardListings();
        List<AuctionEntrySummary> active = entries.stream()
                .filter(entry -> "ACTIVE".equals(normalizedState(entry)))
                .filter(entry -> entry.viewerHasBid() || entry.viewerIsSeller() || entry.viewerIsHighestBidder())
                .toList();
        List<AuctionEntrySummary> endingSoon = entries.stream()
                .filter(entry -> "ACTIVE".equals(normalizedState(entry)))
                .filter(this::entryEndingSoon)
                .toList();
        List<AuctionEntrySummary> claimable = entries.stream()
                .filter(AuctionEntrySummary::canClaim)
                .toList();
        List<AuctionEntrySummary> watching = entries.stream()
                .filter(AuctionEntrySummary::viewerReceivesNotifications)
                .toList();
        List<AuctionEntrySummary> history = entries.stream()
                .filter(entry -> !"ACTIVE".equals(normalizedState(entry)) || isClaimed(entry))
                .toList();
        return cachedDashboard = List.of(
                new DashboardSection("Active", active),
                new DashboardSection("Ending Soon", endingSoon),
                new DashboardSection("Claimable", claimable),
                new DashboardSection("Watching", watching),
                new DashboardSection("History", history)
        );
    }

    private boolean entryEndingSoon(AuctionEntrySummary entry) {
        if (entry == null || entry.endsAt() == null || entry.endsAt().isBlank()) {
            return false;
        }
        try {
            Duration duration = Duration.between(LocalDateTime.now(), LocalDateTime.parse(entry.endsAt()));
            return !duration.isNegative() && duration.toHours() <= 24L;
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    private AuctionAdminDashboardPayload.Player selectedAdminPlayer() {
        if (selectedAdminPlayerId == null) {
            return null;
        }
        return adminDashboard().players().stream()
                .filter(player -> selectedAdminPlayerId.equals(player.playerId()))
                .findFirst()
                .orElse(null);
    }

    private void selectAdminPlayer(AuctionAdminDashboardPayload.Player player) {
        selectedAdminPlayerId = player.playerId();
        adminBanReasonBox = adminBanExpiryBox = null;
        modal = Modal.ADMIN_PLAYER;
        adminBlockCreate = player.blockCreate() || !player.banActive();
        adminBlockBid = player.blockBid() || !player.banActive();
        adminBlockBuyout = player.blockBuyout() || !player.banActive();
        adminBlockWatch = player.blockWatch() || !player.banActive();
        adminBanReasonDraft = player.banActive() ? player.banReason() : "";
        adminBanExpiryDraft = player.banActive() && !"Never".equalsIgnoreCase(player.banExpiresAt()) ? player.banExpiresAt() : "";
        rebuildWidgets();
    }

    private int adminListBottom() {
        return contentTop + contentHeight - 8;
    }

    private int adminPlayerListTop() {
        return contentTop + 36;
    }

    private int adminContentHeight() {
        return switch (adminSection) {
            case OVERVIEW -> adminStatsGridHeight(true) + 382;
            case ECONOMY -> adminStatsGridHeight(false) + adminEconomyReportHeight() + 244;
            case PLAYERS -> adminPlayerListTop() - contentTop + filteredAdminPlayers().size() * 44 + 12;
            case SUSPICION -> 38 + adminDashboard().suspicionSignals().size() * 58;
            case BANNED_ITEMS -> 52 + adminDashboard().bannedEntries().size() * 36;
            case RECOVERY -> 38 + adminDashboard().recoveryEntries().size() * 62;
            case AUDIT -> adminDashboard().auditLog().size() * 46 + 24;
            case AUCTIONS, MODERATION -> auctionListContentHeight() + 40;
        };
    }

    private int adminEconomyReportHeight() {
        int reportCount = adminDashboard().economyReports().size();
        if (reportCount <= 0) {
            return 0;
        }
        int columns = contentWidth >= 620 ? 3 : 1;
        int rows = Math.max(1, (int) Math.ceil(reportCount / (double) columns));
        return rows * 126;
    }

    private void clampAdminScroll() {
        adminScroll = clamp(adminScroll, 0, Math.max(0, adminContentHeight() - contentHeight));
    }

    private void setVisibleInAdminList(AbstractWidget widget) {
        int bottom = adminListBottom();
        boolean visible = widget.getY() >= contentTop && widget.getY() + widget.getHeight() <= bottom;
        widget.visible = visible;
        if (!visible) {
            widget.active = false;
        }
    }

    private String selectedModLabel() {
        if (selectedModId == null || selectedModId.isBlank()) {
            return Component.translatable("All Mods").getString();
        }
        return modDisplayName(selectedModId);
    }

    private String modDisplayName(String modId) {
        if (modId == null || modId.isBlank()) {
            return Component.translatable("All Mods").getString();
        }
        for (AuctionModFilterSummaryPayload summary : modFilterSummaries()) {
            if (modId.equals(summary.modId())) {
                return summary.displayName();
            }
        }
        return modId;
    }

    private List<ModOption> modOptions() {
        String search = modSearchDraft == null ? "" : modSearchDraft.trim().toLowerCase(Locale.ROOT);
        List<ModOption> options = new ArrayList<>();
        options.add(new ModOption("", "All Mods", totalListedModAuctions()));
        for (AuctionModFilterSummaryPayload summary : modFilterSummaries()) {
            if (summary == null || summary.modId() == null || summary.modId().isBlank()) {
                continue;
            }
            String haystack = (summary.displayName() + " " + summary.modId()).toLowerCase(Locale.ROOT);
            if (!search.isBlank() && !haystack.contains(search)) {
                continue;
            }
            options.add(new ModOption(summary.modId(), summary.displayName(), summary.activeAuctionCount()));
        }
        return options;
    }

    private int totalListedModAuctions() {
        int total = 0;
        for (AuctionModFilterSummaryPayload summary : modFilterSummaries()) {
            if (summary != null) {
                total += Math.max(0, summary.activeAuctionCount());
            }
        }
        return total;
    }

    private List<AuctionModFilterSummaryPayload> modFilterSummaries() {
        return payload == null || payload.modFilters() == null ? List.of() : payload.modFilters();
    }

    private List<AuctionSavedSearchPayload> savedSearches() {
        return payload == null || payload.savedSearches() == null ? List.of() : payload.savedSearches();
    }

    private void runSavedSearch(AuctionSavedSearchPayload savedSearch) {
        if (savedSearch == null) {
            return;
        }
        searchDraft = savedSearch.search();
        category = AuctionCategory.fromToken(savedSearch.category());
        sort = AuctionSort.fromToken(savedSearch.sort());
        minPriceDraft = sanitizeMoneyInput(savedSearch.minimumPrice());
        maxPriceDraft = sanitizeMoneyInput(savedSearch.maximumPrice());
        maxHoursLeft = Math.max(0L, savedSearch.maximumHoursLeft());
        selectedModId = savedSearch.modId() == null ? "" : savedSearch.modId();
        if (searchBox != null) {
            searchBox.setValue(searchDraft);
        }
        if (minPriceBox != null) {
            minPriceBox.setValue(minPriceDraft);
        }
        if (maxPriceBox != null) {
            maxPriceBox.setValue(maxPriceDraft);
        }
        marketPage = 0;
        modal = Modal.NONE;
        rebuildWidgets();
        refreshFromServer();
    }

    private void sendSavedSearchAction(String action, AuctionSavedSearchPayload savedSearch) {
        String name = value(savedSearchNameBox, savedSearchNameDraft).trim();
        if ("RENAME_SEARCH".equals(action) && name.isBlank() && savedSearch != null) {
            savedSearchNameDraft = savedSearch.name();
            rebuildWidgets();
            return;
        }
        PacketDistributor.sendToServer(new AuctionActionPayload(
                action,
                savedSearch == null ? null : savedSearch.searchId(),
                null,
                -1,
                List.of(),
                "DELETE_SEARCH".equals(action) ? "" : name,
                "",
                "",
                "",
                "",
                "",
                0,
                "",
                "",
                searchValue(),
                category.name(),
                sort.name(),
                minPriceValue(),
                maxPriceValue(),
                maxHoursLeft,
                selectedModId,
                selectedAccountIdForAction(),
                payload.adminMode()
        ));
    }

    private String savedSearchDetail(AuctionSavedSearchPayload savedSearch) {
        if (savedSearch == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        if (savedSearch.search() != null && !savedSearch.search().isBlank()) {
            parts.add(Component.translatable("Search: {0}", savedSearch.search()).getString());
        }
        String categoryLabel = Component.translatable(AuctionCategory.fromToken(savedSearch.category()).label()).getString();
        parts.add(Component.translatable("Category: {0}", categoryLabel).getString());
        String mod = savedSearch.modId() == null ? "" : savedSearch.modId().trim();
        parts.add(mod.isBlank()
                ? Component.translatable("Any mod").getString()
                : Component.translatable("Mod: {0}", modDisplayName(mod)).getString());
        String price = savedSearchPrice(savedSearch);
        if (!price.isBlank()) {
            parts.add(price);
        }
        long hoursLeft = Math.max(0L, savedSearch.maximumHoursLeft());
        if (hoursLeft > 0L) {
            parts.add(timeFilterLabel(hoursLeft));
        }
        parts.add(Component.translatable(AuctionSort.fromToken(savedSearch.sort()).label()).getString());
        return String.join(Component.translatable(" | ").getString(), parts);
    }

    private String savedSearchPrice(AuctionSavedSearchPayload savedSearch) {
        String min = savedSearch.minimumPrice() == null ? "" : savedSearch.minimumPrice().trim();
        String max = savedSearch.maximumPrice() == null ? "" : savedSearch.maximumPrice().trim();
        if (min.isBlank() && max.isBlank()) {
            return "";
        }
        if (min.isBlank()) {
            return Component.translatable("Price: up to {0}", moneyDisplay(moneyDraft(max))).getString();
        }
        if (max.isBlank()) {
            return Component.translatable("Price: from {0}", moneyDisplay(moneyDraft(min))).getString();
        }
        return Component.translatable("Price: {0} - {1}", moneyDisplay(moneyDraft(min)), moneyDisplay(moneyDraft(max))).getString();
    }

    private void applyFilters() {
        marketPage = 0;
        minPriceDraft = sanitizeMoneyInput(value(minPriceBox, minPriceDraft));
        maxPriceDraft = sanitizeMoneyInput(value(maxPriceBox, maxPriceDraft));
        modal = Modal.NONE;
        rebuildWidgets();
        refreshFromServer();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void renderInventoryGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        Inventory inventory = minecraft.player.getInventory();
        int columns = 9;
        int size = Math.min(inventory.getContainerSize(), 36);
        for (int slot = 0; slot < size; slot++) {
            int col = slot % columns;
            int row = slot / columns;
            int x = inventoryGridLeft + col * 22;
            int y = inventoryGridTop + row * 22;
            boolean selected = selectedInventorySlots.contains(slot);
            boolean hovered = mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20 && inModalBody(mouseY);
            int color = hovered ? GOLD : selected ? GREEN : LINE;
            graphics.fill(x, y, x + 20, y + 20, color);
            graphics.fill(x + 1, y + 1, x + 19, y + 19, selected ? SELECTED : CARD);
            if (selected) {
                graphics.fill(x + 2, y + 2, x + 18, y + 4, 0xFFFFFFFF);
            }
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                if (hovered) hoveredItem = stack;
                graphics.renderItem(stack, x + 2, y + 2);
                graphics.renderItemDecorations(font, stack, x + 2, y + 2);
            }
        }
    }

    private void dragScrollBar(double mouseY) {
        if (dragModal != modal || draggedBar == null) return;
        int value = draggedBar.value(mouseY, grabOffset);
        switch (modal) {
            case NONE -> {
                if (adminSection == AdminSection.AUCTIONS || adminSection == AdminSection.MODERATION) auctionScroll = value;
                else adminScroll = value;
            }
            case FILTER -> filterScroll = value;
            case CREATE, RELIST -> createScroll = value;
            case MOD_FILTER -> modScroll = value;
            case DELIVERY -> deliveryScroll = value;
            case ACCOUNT_SELECTOR -> accountScroll = value;
            case CONFIRM_CREATE -> { confirmationScroll = value; return; }
            case CONTENTS -> { contentsScroll = value; return; }
            case BIDS -> { bidsScroll = value; return; }
            default -> { return; }
        }
        rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        purgeStaleModalWidgetsIfNeeded();
        if (button == 0 && scrollBar != null && scrollBar.contains(mouseX, mouseY)) {
            draggedBar = scrollBar;
            dragModal = modal;
            grabOffset = draggedBar.grab(mouseY);
            setDragging(true);
            if (mouseY < draggedBar.thumbY() || mouseY >= draggedBar.thumbY() + draggedBar.thumbHeight()) dragScrollBar(mouseY);
            return true;
        }
        if (modal == Modal.NONE) {
            if (updateAdminSearch && payload.adminMode() && adminSection == AdminSection.PLAYERS
                    && mouseY >= adminPlayerListTop()) return true;
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (modal == Modal.PICK_ITEMS && clickInventoryGrid(mouseX, mouseY)) {
            return true;
        }
        if (modal == Modal.MOD_FILTER && modSearchBox != null && modSearchBox.mouseClicked(mouseX, mouseY, button)) {
            setFocused(modSearchBox);
            modSearchBox.setFocused(true);
            return true;
        }

        List<? extends GuiEventListener> listeners = children();
        int start = Math.max(0, Math.min(modalChildStart, listeners.size()));
        for (int i = listeners.size() - 1; i >= start; i--) {
            GuiEventListener listener = listeners.get(i);
            if (scrollingWidgets.contains(listener) && !inModalBody(mouseY)) continue;
            if (listener.mouseClicked(mouseX, mouseY, button)) {
                if (!isModalChild(listener)) return true;
                setFocused(listener);
                if (button == 0) {
                    setDragging(true);
                }
                return true;
            }
        }
        clearFocus();
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        purgeStaleModalWidgetsIfNeeded();
        if (button == 0 && draggedBar != null) {
            draggedBar = null;
            setDragging(false);
            return true;
        }
        if (modal == Modal.NONE) {
            return super.mouseReleased(mouseX, mouseY, button);
        }
        GuiEventListener focused = getFocused();
        if (isModalChild(focused) && focused.mouseReleased(mouseX, mouseY, button)) {
            return true;
        }
        setDragging(false);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        purgeStaleModalWidgetsIfNeeded();
        if (button == 0 && draggedBar != null) {
            dragScrollBar(mouseY);
            return true;
        }
        if (modal == Modal.NONE) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        GuiEventListener focused = getFocused();
        return isModalChild(focused) && focused.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        purgeStaleModalWidgetsIfNeeded();
        if (modal == Modal.NONE) {
            if (payload.adminMode()) {
                if ((adminSection == AdminSection.AUCTIONS || adminSection == AdminSection.MODERATION)
                        && mouseY >= auctionListTop() && mouseY <= auctionListBottom()
                        && auctionListContentHeight() > auctionListViewportHeight()) {
                    int rowDelta = (int) Math.signum(scrollY);
                    if (rowDelta == 0) {
                        rowDelta = scrollY > 0.0D ? 1 : -1;
                    }
                    auctionScroll -= rowDelta * Math.min(auctionRowHeight(), auctionListViewportHeight());
                    clampAuctionScroll();
                    rebuildWidgets();
                    return true;
                }
                if (mouseY >= contentTop && mouseY <= adminListBottom() && adminContentHeight() > contentHeight) {
                    adminScroll -= (int) Math.round(scrollY * 24.0D);
                    clampAdminScroll();
                    rebuildWidgets();
                    return true;
                }
                return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
            }
            if (mouseY >= market.cardsY() && mouseY < market.footerY() && scrollY != 0 && pageCount > 1) {
                changeMarketPage(scrollY < 0 ? 1 : -1);
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (modal == Modal.CONFIRM_CREATE) {
            confirmationScroll -= (int) Math.round(scrollY * 22);
            clampModalScrolls();
            return true;
        }
        if ((modal == Modal.CREATE || modal == Modal.RELIST) && descriptionBox != null
                && inModalBody(mouseY) && descriptionBox.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true;
        if (modal == Modal.CREATE || modal == Modal.RELIST || modal == Modal.FILTER || modal == Modal.DELIVERY || modal == Modal.BIDS || modal == Modal.MOD_FILTER || modal == Modal.CONTENTS || modal == Modal.ACCOUNT_SELECTOR) {
            int delta = (int) Math.round(scrollY * 22.0D);
            if (modal == Modal.CREATE || modal == Modal.RELIST) {
                createScroll -= delta;
            } else if (modal == Modal.DELIVERY) {
                deliveryScroll -= delta;
            } else if (modal == Modal.FILTER) {
                filterScroll -= delta;
            } else if (modal == Modal.MOD_FILTER) {
                modScroll -= delta;
            } else if (modal == Modal.CONTENTS) {
                contentsScroll -= delta;
            } else if (modal == Modal.ACCOUNT_SELECTOR) {
                accountScroll -= delta;
            } else {
                bidsScroll -= delta;
            }
            clampModalScrolls();
            if (modal == Modal.CREATE || modal == Modal.RELIST || modal == Modal.FILTER || modal == Modal.DELIVERY || modal == Modal.MOD_FILTER || modal == Modal.ACCOUNT_SELECTOR) {
                rebuildWidgets();
            }
            return true;
        }
        GuiEventListener focused = getFocused();
        if (isModalChild(focused) && focused.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        purgeStaleModalWidgetsIfNeeded();
        if (modal == Modal.NONE) {
            if (payload.adminMode() && adminSection == AdminSection.PLAYERS && keyCode == 70 && hasControlDown()) {
                setFocused(adminSearchBox);
                adminSearchBox.moveCursorToEnd(false);
                adminSearchBox.setHighlightPos(0);
                return true;
            }
            if (!payload.adminMode()) {
                if (keyCode == 70 && hasControlDown() && activeTab != Tab.DASHBOARD) {
                    EditBox target = personalTab() ? personalBox : searchBox;
                    setFocused(target);
                    target.moveCursorToEnd(false);
                    target.setHighlightPos(0);
                    return true;
                }
                if (keyCode == 266 || keyCode == 267) {
                    changeMarketPage(keyCode == 266 ? -1 : 1);
                    return true;
                }
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == 256) {
            closeModal();
            return true;
        }
        if (modal == Modal.MARKET && (keyCode == 266 || keyCode == 267)) {
            tools.next(keyCode == 267 ? 1 : -1);
            return true;
        }
        if (keyCode == 258) {
            List<? extends GuiEventListener> controls = children();
            int count = controls.size() - modalChildStart;
            int current = controls.indexOf(getFocused()) - modalChildStart;
            int direction = hasShiftDown() ? -1 : 1;
            if (current < 0) current = direction == 1 ? -1 : 0;
            for (int step = 1; step <= count; step++) {
                int next = modalChildStart + Math.floorMod(current + direction * step, count);
                if (controls.get(next) instanceof AbstractWidget widget && widget.visible && widget.active) {
                    setFocused(widget);
                    break;
                }
            }
            return true;
        }
        if (modal == Modal.MOD_FILTER && modSearchBox != null && modSearchBox.isFocused() && modSearchBox.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        GuiEventListener focused = getFocused();
        if (isModalChild(focused) && focused.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        purgeStaleModalWidgetsIfNeeded();
        if (modal == Modal.NONE) {
            return super.keyReleased(keyCode, scanCode, modifiers);
        }
        GuiEventListener focused = getFocused();
        return isModalChild(focused) && focused.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        purgeStaleModalWidgetsIfNeeded();
        if (modal == Modal.NONE) {
            return super.charTyped(codePoint, modifiers);
        }
        if (modal == Modal.MOD_FILTER && modSearchBox != null && modSearchBox.isFocused() && modSearchBox.charTyped(codePoint, modifiers)) {
            return true;
        }
        GuiEventListener focused = getFocused();
        if (isModalChild(focused) && focused.charTyped(codePoint, modifiers)) {
            return true;
        }
        return true;
    }

    private boolean clickInventoryGrid(double mouseX, double mouseY) {
        if (!inModalBody(mouseY)) {
            return false;
        }
        if (minecraft != null && minecraft.player != null) {
            int columns = 9;
            int size = Math.min(minecraft.player.getInventory().getContainerSize(), 36);
            for (int slot = 0; slot < size; slot++) {
                int col = slot % columns;
                int row = slot / columns;
                int x = inventoryGridLeft + col * 22;
                int y = inventoryGridTop + row * 22;
                if (mouseX >= x && mouseX <= x + 20 && mouseY >= y && mouseY <= y + 20) {
                    int clickedSlot = slot;
                    ItemStack stack = minecraft.player.getInventory().getItem(clickedSlot);
                    if (stack.isEmpty()) {
                        return true;
                    }
                    if (selectedInventorySlots.contains(clickedSlot)) {
                        selectedInventorySlots = selectedInventorySlots.stream()
                                .filter(selected -> selected != clickedSlot)
                                .toList();
                    } else if (selectedInventorySlots.size() < AuctionItem.MAX_BUNDLE_CONTENTS) {
                        selectedInventorySlots = new ArrayList<>(selectedInventorySlots);
                        selectedInventorySlots.add(clickedSlot);
                    }
                    selectedInventorySlot = selectedInventorySlots.isEmpty() ? -1 : selectedInventorySlots.getFirst();
                    rebuildWidgets();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isModalChild(GuiEventListener listener) {
        if (listener == null || modal == Modal.NONE) {
            return false;
        }
        List<? extends GuiEventListener> listeners = children();
        int start = Math.max(0, Math.min(modalChildStart, listeners.size()));
        for (int i = start; i < listeners.size(); i++) {
            if (listeners.get(i) == listener) {
                return true;
            }
        }
        return false;
    }

    private List<AuctionEntrySummary> visibleEntries() {
        if (payload.adminMode()) {
            if (adminSection == AdminSection.MODERATION) {
                List<AuctionEntrySummary> entries = new ArrayList<>();
                entries.addAll(adminDashboard().failedSettlements());
                entries.addAll(adminDashboard().restrictedListings().stream()
                        .filter(entry -> entries.stream().noneMatch(existing -> existing.auctionId().equals(entry.auctionId())))
                        .toList());
                return entries;
            }
            return adminSection == AdminSection.AUCTIONS ? payload.browseListings() : List.of();
        }
        return switch (activeTab) {
            case DASHBOARD -> dashboardSections().get(dashboardIndex).entries();
            case BROWSE -> payload.browseListings();
            case MY_BIDS -> personalListings(payload.myBids());
            case MY_AUCTIONS -> personalListings(payload.myAuctions());
        };
    }

    private String modalTitle() {
        return switch (modal) {
            case BID -> bidReviewFresh ? "Confirm Bid" : bidActionLabel(selectedAuction);
            case BUYOUT -> "Confirm buyout";
            case CANCEL_LISTING -> "Cancel this auction?";
            case PICK_ITEMS -> "Create Auction";
            case MARKET -> "Market tools";
            case CREATE -> "Listing details";
            case RELIST -> "Relist Auction";
            case CONFIRM_CREATE -> "Confirm Auction";
            case DATE_PICKER -> "Select End Date & Time";
            case BIDS -> "Auction details";
            case DELIVERY -> "Delivery Storage";
            case FILTER -> "Filters";
            case MOD_FILTER -> "Choose Mod";
            case CONTENTS -> "Auction Contents";
            case ACCOUNT_SELECTOR -> "Choose Account";
            case ADMIN_PLAYER -> "Players";
            case ADMIN_FORCE_CANCEL -> "Force Cancel Auction";
            case NONE -> "";
        };
    }

    private String nextBidValue(AuctionEntrySummary entry) {
        if (entry == null) {
            return "";
        }
        try {
            if (entry.bidCount() == 0 || entry.sealedBid() && !entry.sealedBidRevealed()) {
                return moneyDraft(entry.startingBid()).max(BigDecimal.ONE).stripTrailingZeros().toPlainString();
            }
            return moneyDraft(entry.currentBid()).add(BigDecimal.valueOf(payload.rules().increment())).stripTrailingZeros().toPlainString();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private String bidActionLabel(AuctionEntrySummary entry) {
        if (entry != null && entry.sealedBid()) {
            return entry.viewerHasBid() ? "Raise Sealed Bid" : "Place Sealed Bid";
        }
        return entry != null && entry.viewerHasBid() ? "Raise Bid" : "Place Bid";
    }

    private String currentBidText(AuctionEntrySummary entry) {
        if (entry == null) {
            return "";
        }
        if (entry.sealedBid() && !entry.sealedBidRevealed()) {
            return Component.translatable("Sealed").getString();
        }
        return entry.currentBid();
    }

    private String auctionFormatLabel(boolean sealedBid) {
        return Component.translatable(sealedBid ? "Sealed Bid" : "Normal Auction").getString();
    }

    private String timeFilterLabel() {
        return timeFilterLabel(maxHoursLeft);
    }

    private String timeFilterLabel(long hoursLeft) {
        if (hoursLeft == 0L) {
            return Component.translatable("Any Time").getString();
        }
        if (hoursLeft == 1L) {
            return Component.translatable("Under 1 Hour").getString();
        }
        if (hoursLeft == 24L) {
            return Component.translatable("Under 24 Hours").getString();
        }
        return Component.translatable("Under 7 Days").getString();
    }

    private String timeLeft(String rawEnd, String state) {
        if (!"ACTIVE".equals(state)) {
            return Component.translatable(state).getString();
        }
        try {
            Duration duration = Duration.between(LocalDateTime.now(), LocalDateTime.parse(rawEnd));
            if (duration.isNegative() || duration.isZero()) {
                return Component.translatable("Ended").getString();
            }
            if (duration.toSeconds() < 60) return Component.translatable("{0}s", duration.toSeconds()).getString();
            long days = duration.toDays();
            long hours = duration.toHoursPart();
            long minutes = duration.toMinutesPart();
            if (days > 0) {
                return Component.translatable("{0}d {1}h", days, hours).getString();
            }
            if (hours > 0) {
                return Component.translatable("{0}h {1}m", hours, minutes).getString();
            }
            return Component.translatable("{0}m", Math.max(1, minutes)).getString();
        } catch (DateTimeParseException exception) {
            return "";
        }
    }

    private String timeAgo(String rawTimestamp) {
        try {
            Duration duration = Duration.between(LocalDateTime.parse(rawTimestamp), LocalDateTime.now());
            if (duration.isNegative()) {
                duration = Duration.ZERO;
            }
            long days = duration.toDays();
            if (days > 0) {
                return Component.translatable("{0}d ago", days).getString();
            }
            long hours = duration.toHours();
            if (hours > 0) {
                return Component.translatable("{0}h ago", hours).getString();
            }
            long minutes = duration.toMinutes();
            if (minutes > 0) {
                return Component.translatable("{0}m ago", minutes).getString();
            }
            return Component.translatable("just now").getString();
        } catch (DateTimeParseException exception) {
            return rawTimestamp == null ? "" : rawTimestamp;
        }
    }

    private boolean adminCanForceCancel(AuctionEntrySummary entry) {
        if (entry == null) {
            return false;
        }
        String state = normalizedState(entry);
        return !"CLAIMED".equals(state) && !"CANCELLED".equals(state);
    }

    private boolean isClaimed(AuctionEntrySummary entry) {
        return "CLAIMED".equals(normalizedState(entry));
    }

    private String normalizedState(AuctionEntrySummary entry) {
        return entry == null || entry.state() == null ? "" : entry.state().trim().toUpperCase(Locale.ROOT);
    }

    private List<String> itemMetadataLines(ItemStack stack, int maxWidth, int maxLines) {
        if (stack == null || stack.isEmpty() || minecraft == null || maxLines <= 0) {
            return List.of();
        }
        Item.TooltipContext context = minecraft.level == null ? Item.TooltipContext.EMPTY : Item.TooltipContext.of(minecraft.level);
        return stack.getTooltipLines(context, minecraft.player, TooltipFlag.Default.NORMAL).stream()
                .skip(1)
                .map(Component::getString)
                .filter(line -> line != null && !line.isBlank())
                .limit(maxLines)
                .map(line -> trimToWidth(line, maxWidth))
                .toList();
    }

    private List<String> fullItemMetadataLines(ItemStack stack, int maxWidth) {
        return itemMetadataLines(stack, maxWidth, Integer.MAX_VALUE);
    }

    private String readableDateTime(String rawTime) {
        if (rawTime == null || rawTime.isBlank()) {
            return "";
        }
        try {
            LocalDateTime time = LocalDateTime.parse(rawTime);
            String month = time.getMonth().getDisplayName(TextStyle.SHORT, Locale.ROOT);
            return Component.translatable("{0} {1}, {2}", Component.translatable(month), time.getDayOfMonth(), timeLabel(time.getHour(), time.getMinute())).getString();
        } catch (DateTimeParseException exception) {
            return rawTime;
        }
    }

    private String durationFromNow(String rawTime) {
        try {
            Duration duration = Duration.between(LocalDateTime.now(), LocalDateTime.parse(rawTime));
            if (duration.isNegative() || duration.isZero()) {
                return Component.translatable("now").getString();
            }
            long days = duration.toDays();
            long hours = duration.toHoursPart();
            long minutes = duration.toMinutesPart();
            if (days > 0) {
                return Component.translatable("{0}d {1}h", days, hours).getString();
            }
            if (hours > 0) {
                return Component.translatable("{0}h {1}m", hours, minutes).getString();
            }
            return Component.translatable("{0}m", Math.max(1, duration.toMinutes())).getString();
        } catch (DateTimeParseException exception) {
            return "";
        }
    }

    private List<AuctionBidSummary> acceptedBids(AuctionEntrySummary entry) {
        if (entry == null) {
            return List.of();
        }
        if (cachedBidEntry == entry) return cachedBids;
        cachedBidEntry = entry;
        return cachedBids = entry.bidHistory().stream()
                .filter(AuctionBidSummary::accepted)
                .sorted(this::compareBids)
                .toList();
    }

    private int compareBids(AuctionBidSummary left, AuctionBidSummary right) {
        int amount = moneyDraft(right.amount()).compareTo(moneyDraft(left.amount()));
        if (amount != 0) {
            return amount;
        }
        String rightTime = right.timestamp() == null ? "" : right.timestamp();
        String leftTime = left.timestamp() == null ? "" : left.timestamp();
        return rightTime.compareTo(leftTime);
    }

    private String localPlayerName() {
        if (minecraft != null && minecraft.player != null) {
            return minecraft.player.getName().getString();
        }
        return Component.translatable("Player").getString();
    }

    private int rarityColor(String rarity) {
        return switch (rarity == null ? "" : rarity.toLowerCase()) {
            case "uncommon" -> 0xFF55FF55;
            case "rare" -> 0xFF5555FF;
            case "epic" -> 0xFFAA00AA;
            case "legendary" -> 0xFFFFAA00;
            default -> 0xFFAAAAAA;
        };
    }

    private String labelCount(int count) {
        return count <= 0 ? "" : " (" + count + ")";
    }

    private BigDecimal listingFeePreview() {
        return moneyDraft(startingBidDraft)
                .multiply(BigDecimal.valueOf(Math.max(0.0D, payload.listingFeeRate())))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String listingFeeRateLabel() {
        return BigDecimal.valueOf(Math.max(0.0D, payload.listingFeeRate()))
                .multiply(BigDecimal.valueOf(100L))
                .stripTrailingZeros()
                .toPlainString();
    }

    private BigDecimal moneyDraft(String raw) {
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            String cleaned = raw.trim().replace(",", "");
            BigDecimal multiplier = BigDecimal.ONE;
            if (!cleaned.isEmpty()) {
                char suffix = Character.toUpperCase(cleaned.charAt(cleaned.length() - 1));
                multiplier = switch (suffix) {
                    case 'K' -> BigDecimal.valueOf(1_000L);
                    case 'M' -> BigDecimal.valueOf(1_000_000L);
                    case 'B' -> BigDecimal.valueOf(1_000_000_000L);
                    case 'T' -> BigDecimal.valueOf(1_000_000_000_000L);
                    default -> BigDecimal.ONE;
                };
                if (multiplier.compareTo(BigDecimal.ONE) > 0) {
                    cleaned = cleaned.substring(0, cleaned.length() - 1);
                }
            }
            cleaned = cleaned.replaceAll("[^0-9+\\-.]", "");
            if (cleaned.isBlank() || "-".equals(cleaned) || "+".equals(cleaned) || ".".equals(cleaned)) {
                return BigDecimal.ZERO;
            }
            return new BigDecimal(cleaned).multiply(multiplier).max(BigDecimal.ZERO);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    private String moneyDisplay(BigDecimal amount) {
        return UasMoneyFormatter.display(amount);
    }

    private boolean isZeroMoneyLabel(String label) {
        return moneyDraft(label).compareTo(BigDecimal.ZERO) <= 0;
    }

    private String trimToWidth(String text, int maxWidth) {
        if (text == null || text.isBlank() || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "...";
        int widthWithoutEllipsis = Math.max(0, maxWidth - font.width(ellipsis));
        return font.plainSubstrByWidth(text, widthWithoutEllipsis) + ellipsis;
    }

    private List<String> wrapText(String text, int maxWidth, int maxLines) {
        if (text == null || text.isBlank() || maxWidth <= 0 || maxLines <= 0) {
            return List.of();
        }
        String remaining = text.trim().replace('\n', ' ');
        List<String> lines = new ArrayList<>();
        while (!remaining.isBlank() && lines.size() < maxLines) {
            String line = font.plainSubstrByWidth(remaining, maxWidth);
            if (line.length() < remaining.length()) {
                int lastSpace = line.lastIndexOf(' ');
                if (lastSpace > 8) {
                    line = line.substring(0, lastSpace);
                }
            }
            line = line.trim();
            if (line.isEmpty()) {
                break;
            }
            lines.add(line);
            remaining = remaining.substring(Math.min(line.length(), remaining.length())).trim();
        }
        if (!remaining.isBlank() && !lines.isEmpty()) {
            String last = lines.remove(lines.size() - 1);
            lines.add(trimToWidth(last + "...", maxWidth));
        }
        return lines;
    }

    private String searchValue() {
        return value(searchBox);
    }

    private String minPriceValue() {
        return sanitizeMoneyInput(value(minPriceBox, minPriceDraft));
    }

    private String maxPriceValue() {
        return sanitizeMoneyInput(value(maxPriceBox, maxPriceDraft));
    }

    private String value(EditBox box) {
        return box == null ? "" : box.getValue();
    }

    private String value(EditBox box, String fallback) {
        if (box == null) {
            return fallback == null ? "" : fallback;
        }
        return box.getValue();
    }

    private String value(AuctionTextArea box, String fallback) {
        if (box == null) {
            return fallback == null ? "" : fallback;
        }
        return box.getValue();
    }

}
