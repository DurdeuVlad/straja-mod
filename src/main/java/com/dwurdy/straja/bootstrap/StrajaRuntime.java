package com.dwurdy.straja.bootstrap;

import com.dwurdy.straja.adapter.out.delivery.EnvelopeDeliveryProvider;
import com.dwurdy.straja.adapter.out.economy.ItemCoinCurrencyProvider;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftServerGateway;
import com.dwurdy.straja.adapter.out.persistence.NbtStore;
import com.dwurdy.straja.adapter.out.persistence.SavedPlayerStateRepository;
import com.dwurdy.straja.adapter.out.persistence.SavedStores;
import com.dwurdy.straja.adapter.out.persistence.StoreAccess;
import com.dwurdy.straja.adapter.out.persistence.StrajaDataProvider;
import com.dwurdy.straja.adapter.in.compat.OptionalModCompatibility;
import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.Clock;
import com.dwurdy.straja.application.port.out.IdGenerator;
import com.dwurdy.straja.application.port.out.RollSource;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.service.AuditService;
import com.dwurdy.straja.application.service.EquipmentService;
import com.dwurdy.straja.application.service.GuardService;
import com.dwurdy.straja.application.service.PlayerService;
import com.dwurdy.straja.config.StrajaServerConfig;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.MinecraftServer;
import com.dwurdy.straja.domain.model.Text;

/**
 * Composition root: assembles policies + outbound adapters into the
 * application context and the application services. Rebuilt per server start.
 */
public final class StrajaRuntime {
    private static volatile StrajaRuntime instance;

    private final MinecraftServer server;
    private final StrajaPolicies policies;
    private final OptionalModCompatibility.Profile compatibility;
    private final StrajaContext ctx;
    private final MinecraftServerGateway serverGateway;
    private final PlayerService players;
    private final AuditService audit;
    private final EquipmentService equipment;
    private final GuardService guards;
    private final com.dwurdy.straja.application.service.ArmoryService armory;
    private final com.dwurdy.straja.application.service.NpcAdminService npcs;
    private final com.dwurdy.straja.application.service.MissionService missions;
    private final com.dwurdy.straja.application.service.CustodyService custody;
    private final com.dwurdy.straja.application.service.FriskService frisks;
    private final com.dwurdy.straja.application.service.MarkService marks;
    private final com.dwurdy.straja.application.service.SurrenderService surrenders;
    private final com.dwurdy.straja.application.service.CorruptionService corruptions;
    private final com.dwurdy.straja.application.service.PatrolService patrols;
    private final com.dwurdy.straja.application.service.PrisonService prison;
    private final com.dwurdy.straja.application.service.FineService fines;
    private final com.dwurdy.straja.application.service.DebtService debt;
    private final com.dwurdy.straja.application.service.ComplaintService complaints;
    private final com.dwurdy.straja.application.service.ReportService reports;
    private final com.dwurdy.straja.application.service.AudienceService audiences;
    private final com.dwurdy.straja.application.service.DelegationService delegation;
    private final com.dwurdy.straja.application.service.EmergencyService emergency;
    private com.dwurdy.straja.application.service.AdminService admin;
    private com.dwurdy.straja.application.service.AdminToolService adminTools;
    private final com.dwurdy.straja.application.service.RoomService rooms;
    private final com.dwurdy.straja.application.service.ArchiveService archive;
    private final com.dwurdy.straja.application.service.IdentityCardService identityCards;
    private final com.dwurdy.straja.application.service.ArtifactRegistryService artifactRegistry;
    private final com.dwurdy.straja.application.service.ForgeryService forgery;
    private final com.dwurdy.straja.application.service.ForgeryDetectionService forgeryDetection;
    private final com.dwurdy.straja.application.service.PatrolGuideService patrolGuide;
    private com.dwurdy.straja.application.service.SeizureService seizure;
    private final com.dwurdy.straja.application.service.SecretaryService secretary;
    private final com.dwurdy.straja.application.service.MigrationService migration;
    private final com.dwurdy.straja.application.service.FormSessionService formSessions;
    private volatile com.dwurdy.straja.adapter.in.form.FormSubmissionRouter npcFormRouter;
    private final com.dwurdy.straja.application.service.PolicyService policyService;
    private final com.dwurdy.straja.application.service.CommissionerBootstrapService commissionerBootstrap;
    private final com.dwurdy.straja.application.service.IncidentService incidents;
    private final com.dwurdy.straja.application.service.DispatchService dispatch;
    private final com.dwurdy.straja.application.service.ManhuntService manhunts;
    private final com.dwurdy.straja.application.service.TransferService transfers;
    private final com.dwurdy.straja.application.service.EscapeService escapes;
    private com.dwurdy.straja.application.service.PrisonJobService prisonJobs;
    private com.dwurdy.straja.application.service.ParoleService parole;
    private final com.dwurdy.straja.application.service.BoloService bolos;
    private final com.dwurdy.straja.application.service.BountyService bounties;
    private final com.dwurdy.straja.application.service.PosterService posters;
    private final com.dwurdy.straja.application.service.ProtocolService protocol;
    private final com.dwurdy.straja.application.service.StorageService storage;
    private final com.dwurdy.straja.application.service.CheckpointService checkpoints;
    private final com.dwurdy.straja.application.service.MerchantDeskService desks;
    private final com.dwurdy.straja.application.service.LaborCampService laborCamps;
    private final com.dwurdy.straja.application.service.WantedService wanted;
    private final com.dwurdy.straja.application.service.EvidenceService evidence;
    private final com.dwurdy.straja.application.service.ArrestRecordService arrestRecords;
    private final com.dwurdy.straja.application.service.ReputationService reputation;
    private final com.dwurdy.straja.application.service.RpExpansionService expansion;
    private final com.dwurdy.straja.application.service.OperationRecoveryService v2Operations;
    private final com.dwurdy.straja.application.service.PersonnelService v2Personnel;
    private final com.dwurdy.straja.application.service.AuthorizationService v2Authorization;
    private final com.dwurdy.straja.application.service.PromotionService v2Promotions;
    private final com.dwurdy.straja.application.service.JoinRequestService v2JoinRequests;
    private final com.dwurdy.straja.application.service.StationService v2Stations;
    private final com.dwurdy.straja.application.service.DocumentService v2Documents;
    private final com.dwurdy.straja.application.service.EquipmentLedgerService v2EquipmentLedger;
    private final com.dwurdy.straja.application.service.MobilizationService v2Mobilizations;
    private final com.dwurdy.straja.application.service.CampaignService v2Campaigns;
    private final com.dwurdy.straja.application.service.ArmyService v2Army;
    private final com.dwurdy.straja.application.service.SettlementService v2Settlements;
    private final com.dwurdy.straja.application.service.MissionV2Service v2Missions;
    private final com.dwurdy.straja.application.service.MissionGeneratorService v2Generators;
    private final com.dwurdy.straja.application.service.OutboxService v2Outbox;
    private final com.dwurdy.straja.application.service.OutboxDispatcher v2OutboxDispatcher;
    private final com.dwurdy.straja.application.port.out.DiscordWebhookGateway v2DiscordGateway;
    private final com.dwurdy.straja.application.port.out.PersonnelRepository v2PersonnelRepository;
    private final com.dwurdy.straja.application.port.out.PromotionRepository v2PromotionRepository;
    private final com.dwurdy.straja.application.port.out.CampaignRepository v2CampaignRepository;
    private final com.dwurdy.straja.application.port.out.MissionRepository v2MissionRepository;
    private final com.dwurdy.straja.application.service.ComplaintEscalationService v2ComplaintEscalation;
    private final com.dwurdy.straja.application.service.ConsistencyService v2Consistency;
    private final com.dwurdy.straja.application.port.out.MutableClock clock;
    private final com.dwurdy.straja.adapter.in.test.TestPlayerRegistry testPlayers =
            new com.dwurdy.straja.adapter.in.test.TestPlayerRegistry();
    private final String bootId = UUID.randomUUID().toString();

    private com.dwurdy.straja.application.service.LetterService letters;
    private final com.dwurdy.straja.application.service.PayrollService payroll;

    private final com.dwurdy.straja.application.service.MissionBoardService missionBoard;

    public com.dwurdy.straja.application.service.MissionBoardService missionBoard() {
        return missionBoard;
    }

    public com.dwurdy.straja.application.service.PayrollService payroll() {
        return payroll;
    }

    /** Envelope mail when that mod is installed, else books through the Straja post. */
    private com.dwurdy.straja.application.port.out.DeliveryProvider delivery() {
        return net.neoforged.fml.ModList.get().isLoaded("envelope")
                ? new EnvelopeDeliveryProvider(server, policies)
                : new com.dwurdy.straja.adapter.out.delivery.LetterDeliveryProvider(this::letters);
    }

    public com.dwurdy.straja.application.service.LetterService letters() {
        return letters;
    }

    private StrajaRuntime(MinecraftServer server) {
        this.server = server;
        this.policies = StrajaServerConfig.toPolicies();
        this.compatibility = OptionalModCompatibility.detect();
        OptionalModCompatibility.applyFailSafe(compatibility, policies);
        OptionalModCompatibility.log(compatibility);
        this.serverGateway = new MinecraftServerGateway(server);
        StoreAccess stores = name -> new NbtStore(StrajaDataProvider.get(server, name));

        this.clock = new com.dwurdy.straja.application.port.out.MutableClock();

        // In test mode the server view also sees virtual players so console
        // scenarios exercise the same findPlayer/notify paths as real players.
        // The surface is local-only: test commands can never be enabled outside
        // local environments.
        boolean testSurface = policies.testCommandsEnabled && policies.isLocalEnvironment();
        com.dwurdy.straja.application.port.out.ServerGateway serverView = testSurface
                ? new com.dwurdy.straja.application.port.out.ServerGateway() {
                    @Override public java.util.List<com.dwurdy.straja.application.port.out.PlayerGateway> onlinePlayers() {
                        var list = new java.util.ArrayList<>(serverGateway.onlinePlayers());
                        list.addAll(testPlayers.all());
                        return list;
                    }
                    @Override public com.dwurdy.straja.application.port.out.PlayerGateway findPlayer(String nameOrUuid) {
                        var real = serverGateway.findPlayer(nameOrUuid);
                        if (real != null) return real;
                        var virtual = testPlayers.get(nameOrUuid);
                        if (virtual == null) {
                            try { virtual = testPlayers.byUuid(java.util.UUID.fromString(nameOrUuid)); }
                            catch (IllegalArgumentException ignored) {}
                        }
                        return virtual != null && virtual.isOnline() ? virtual : null;
                    }
                    @Override public long tickCount() { return serverGateway.tickCount(); }
                }
                : serverGateway;

        AtomicLong sequence = new AtomicLong();
        IdGenerator ids = new IdGenerator() {
            @Override public String newId(String prefix) {
                return prefix + "-" + sequence.incrementAndGet() + "-" + UUID.randomUUID().toString().substring(0, 8);
            }
            @Override public String token() {
                return UUID.randomUUID().toString();
            }
        };

        this.ctx = new StrajaContext(
                policies,
                clock,
                ids,
                serverView,
                new SavedPlayerStateRepository(stores),
                new SavedStores.Setup(stores),
                new SavedStores.Audit(stores, () -> policies.auditRetentionLimit),
                new SavedStores.Inbox(stores),
                new SavedStores.Missions(stores),
                new SavedStores.Fines(stores),
                new SavedStores.Prison(stores),
                new SavedStores.Rooms(stores),
                new SavedStores.Complaints(stores),
                new SavedStores.Reports(stores),
                new SavedStores.Audiences(stores),
                new SavedStores.Emergency(stores),
                new SavedStores.MissionTemplates(stores),
                new SavedStores.Custody(stores),
                new SavedStores.Archive(stores),
                new SavedStores.Npcs(stores),
                new SavedStores.Test(stores),
                new ItemCoinCurrencyProvider(() -> policies.coinItemIds),
                delivery(),
                new com.dwurdy.straja.adapter.out.minecraft.MinecraftWorldGateway(server),
                new com.dwurdy.straja.adapter.out.faction.ScoreboardFactionGateway(server),
                new SavedStores.AdminTools(stores),
                new SavedStores.IdentityCards(stores),
                new SavedStores.Incidents(stores),
                new SavedStores.Dispatch(stores),
                new SavedStores.Manhunts(stores),
                new SavedStores.Transfers(stores),
                new SavedStores.Escapes(stores),
                new SavedStores.Bolos(stores),
                new SavedStores.Bounties(stores),
                new SavedStores.Evidence(stores),
                new SavedStores.ArrestRecords(stores),
                new SavedStores.Reputation(stores),
                new SavedStores.Storage(stores),
                new SavedStores.LawCheckpoints(stores),
                new SavedStores.InspectionLedger(stores),
                new SavedStores.PrisonerRegister(stores),
                new SavedStores.LaborCamps(stores),
                new SavedStores.MerchantDesks(stores),
                new com.dwurdy.straja.adapter.out.minecraft.MinecraftContainerGateway(server),
                com.dwurdy.straja.adapter.out.npc.customnpcs.CustomNpcsGuardGateway.create(server),
                new com.dwurdy.straja.adapter.out.minecraft.MinecraftDeepScanGateway(server,
                        () -> policies.nestedContainerDepth),
                new SavedStores.Jobs(stores),
                new SavedStores.Paroles(stores));

        this.v2PersonnelRepository = new SavedStores.Personnel(stores);
        this.v2PromotionRepository = new SavedStores.Promotions(stores);
        var personnelRepository = v2PersonnelRepository;
        var promotionRepository = v2PromotionRepository;
        var stationRepository = new SavedStores.Stations(stores);
        var documentRepository = new SavedStores.Documents(stores);
        var equipmentRepository = new SavedStores.EquipmentLedger(stores);
        var mobilizationRepository = new SavedStores.Mobilizations(stores);
        this.v2CampaignRepository = new SavedStores.Campaigns(stores);
        var campaignRepository = v2CampaignRepository;
        var settlementRepository = new SavedStores.Settlements(stores);
        var operationRepository = new SavedStores.Operations(stores);
        var outboxRepository = new SavedStores.Outbox(stores);
        this.v2Operations = new com.dwurdy.straja.application.service.OperationRecoveryService(
                operationRepository, clock, ids);
        this.v2Personnel = new com.dwurdy.straja.application.service.PersonnelService(
                personnelRepository, clock, ids);
        this.v2Authorization = new com.dwurdy.straja.application.service.AuthorizationService(
                personnelRepository, stationRepository, mobilizationRepository, clock);
        this.v2Personnel.useAuthorization(this.v2Authorization);
        this.v2Promotions = new com.dwurdy.straja.application.service.PromotionService(
                promotionRepository, personnelRepository, v2Authorization, clock, ids);

        this.v2Stations = new com.dwurdy.straja.application.service.StationService(
                stationRepository, clock, ids);
        this.v2Personnel.useStationService(v2Stations);
        this.v2Documents = new com.dwurdy.straja.application.service.DocumentService(
                documentRepository, clock, ids, v2Authorization, v2Operations);
        this.v2Personnel.useDocumentService(v2Documents);
        this.v2EquipmentLedger = new com.dwurdy.straja.application.service.EquipmentLedgerService(
                equipmentRepository, clock, ids, v2Authorization);
        this.v2EquipmentLedger.useDocumentService(v2Documents);
        this.v2EquipmentLedger.useStationService(v2Stations);
        this.v2Mobilizations = new com.dwurdy.straja.application.service.MobilizationService(
                mobilizationRepository, personnelRepository, v2Authorization, clock, ids);
        this.v2Campaigns = new com.dwurdy.straja.application.service.CampaignService(
                campaignRepository, clock, ids, v2Authorization);
        this.v2Army = new com.dwurdy.straja.application.service.ArmyService(
                new SavedStores.Army(stores), personnelRepository, clock, ids, policies);
        this.v2Settlements = new com.dwurdy.straja.application.service.SettlementService(
                settlementRepository, clock, ids, this.ctx.currency());
        this.v2Settlements.reconcile();
        this.v2Mobilizations.useSettlementService(v2Settlements, () -> policies.mobilizationPay);
        this.v2MissionRepository = this.ctx.missions();
        this.v2Missions = new com.dwurdy.straja.application.service.MissionV2Service(
                v2MissionRepository, v2Authorization, v2Settlements, clock, ids);
        this.v2Missions.useCampaignService(v2Campaigns);
        this.v2Generators = new com.dwurdy.straja.application.service.MissionGeneratorService();
        this.v2Generators.registerDefaults();
        this.v2JoinRequests = new com.dwurdy.straja.application.service.JoinRequestService(
                new SavedStores.JoinRequests(stores), v2Personnel, v2Authorization,
                () -> v2Generators.professions(), clock, ids);
        this.v2Outbox = new com.dwurdy.straja.application.service.OutboxService(
                outboxRepository, clock, ids);
        this.v2OutboxDispatcher = new com.dwurdy.straja.application.service.OutboxDispatcher();
        this.v2DiscordGateway = new com.dwurdy.straja.adapter.out.discord.DiscordWebhookGateway(
                policies.discordWebhookUrl);
        this.v2Outbox.recoverInFlight();
        this.v2Personnel.onAuthorized(record -> v2Outbox.enqueue(
                "PERSONNEL_AUTHORIZED", "personnel:" + record.playerUuid + ":v" + record.version,
                com.dwurdy.straja.application.service.OutboxService.SafePayload.projection(
                        "PERSONNEL_AUTHORIZED", record.serviceNumber, record.playerUuid)));
        this.v2Promotions.onApproved(application -> v2Outbox.enqueue(
                "PROMOTION_COMPLETED", "promotion:" + application.applicationId + ":v" + application.version,
                com.dwurdy.straja.application.service.OutboxService.SafePayload.projection(
                        "PROMOTION_COMPLETED", application.applicationId, application.subjectUuid)));
        // An approval intent is persisted before its personnel projection.
        // Reconcile it after the outbox listener is installed so a recovered
        // approval can emit the same idempotent notification as a live one.
        this.v2Promotions.reconcileApprovals();
        reconcileV2OutboxIntents();
        this.v2Campaigns.onLifecycle(campaign -> {
            String type = campaign.status == com.dwurdy.straja.domain.model.MissionCampaign.CampaignStatus.ACTIVE
                    ? "CAMPAIGN_STARTED" : "CAMPAIGN_ENDED";
            v2Outbox.enqueue(type, type + ":" + campaign.campaignId + ":v" + campaign.version,
                    com.dwurdy.straja.application.service.OutboxService.SafePayload.projection(
                            type, campaign.campaignId, campaign.stationId));
        });
        this.v2Missions.onPublished(mission -> v2Outbox.enqueue(
                "IMPORTANT_MISSION_CREATED", "mission:" + mission.id,
                com.dwurdy.straja.application.service.OutboxService.SafePayload.projection(
                        "IMPORTANT_MISSION_CREATED", mission.id, mission.beneficiaryUuid)));
        this.v2Consistency = new com.dwurdy.straja.application.service.ConsistencyService(
                personnelRepository, stationRepository, equipmentRepository, operationRepository,
                settlementRepository, campaignRepository, outboxRepository);
        this.v2ComplaintEscalation = new com.dwurdy.straja.application.service.ComplaintEscalationService(
                this.ctx.complaints(), clock, ids, v2Authorization,
                jurisdiction -> v2Personnel.findFirstByGrade(com.dwurdy.straja.domain.model.CareerGrade.OFFICER_CAPTAIN,
                        jurisdiction, clock.nowMillis()), () -> policies.complaintSlaMillis);
        this.v2Stations.ensureDefault(this.ctx.setup().read());

        this.players = new PlayerService(ctx);
        this.v2Missions.usePlayerService(players, policies);
        this.v2Promotions.usePlayerService(players, policies);
        // Operation turnout pays service blocks into the same wallet missions
        // use — the army feeds the promotion economy, never a parallel one.
        this.v2Army.useAwardHook((uuid, blocks) -> {
            try {
                java.util.UUID id = java.util.UUID.fromString(uuid);
                var state = players.state(id);
                if (state != null) {
                    state.serviceBlocks += Math.max(0, blocks);
                    players.save(id, state);
                }
            } catch (IllegalArgumentException invalidUuid) {
                // Synthetic/test uuids carry no wallet — drop the award.
            }
        });
        this.players.useV2Authority(v2Personnel, v2Authorization);
        this.audit = new AuditService(ctx);
        this.v2ComplaintEscalation.useAuditService(this.audit);
        this.v2Promotions.useAuditService(this.audit);
        this.v2JoinRequests.useAuditService(this.audit);
        this.equipment = new EquipmentService(ctx);
        this.guards = new GuardService(ctx, players, audit, equipment, this::bootId);
        this.guards.useV2Promotions(v2Promotions);
        this.guards.useV2Personnel(v2Personnel);
        this.guards.useV2Settlements(v2Settlements);
        this.guards.useV2PersonnelProjection(player -> {
            try {
                v2Personnel.projectLegacy(player.uuid(), ctx.players().read(player.uuid()),
                        player.uuid().toString());
            } catch (RuntimeException ignored) {
                // Legacy projection is best-effort; V2 decisions still fail closed.
            }
        });
        this.guards.useV2PersonnelAuthorization((actor, target, rank) -> {
            try {
                var grade = com.dwurdy.straja.domain.model.CareerGrade.fromLegacyRank(
                        com.dwurdy.straja.domain.model.Rank.of(rank));
                if (grade == null) grade = com.dwurdy.straja.domain.model.CareerGrade.MILITARY_TRAINEE;
                v2Personnel.authorize(actor.uuid().toString(), target.uuid().toString(), grade,
                        grade.fullTimeRequired() ? com.dwurdy.straja.domain.model.EmploymentMode.FULL_TIME
                                : com.dwurdy.straja.domain.model.EmploymentMode.PART_TIME,
                        "COMMISSIONER_DIRECT", "hq", "authorize:" + target.uuid());
                return true;
            } catch (RuntimeException error) {
                return false;
            }
        });
        this.armory = new com.dwurdy.straja.application.service.ArmoryService(ctx, players, audit);
        this.npcs = new com.dwurdy.straja.application.service.NpcAdminService(ctx);
        this.missions = new com.dwurdy.straja.application.service.MissionService(ctx, players, audit);
        this.custody = new com.dwurdy.straja.application.service.CustodyService(ctx, players, audit);
        this.frisks = new com.dwurdy.straja.application.service.FriskService(ctx, audit);
        this.frisks.useCustody(custody);
        this.prison = new com.dwurdy.straja.application.service.PrisonService(ctx, players, audit, custody);
        this.seizure = new com.dwurdy.straja.application.service.SeizureService(ctx, audit);
        this.prison.useSeizure(seizure);
        // #234: the debt ledger — late-bound into fines (FINE_PAY) and prison
        // (pending book notices drained beside locker belongings at login).
        this.debt = new com.dwurdy.straja.application.service.DebtService(ctx, audit);
        this.debt.usePlayers(this.players);
        // DEBT-2: the levy pulls custody coins through the seizure engine.
        this.debt.useSeizure(seizure);
        this.prison.useDebt(this.debt);
        // M4 uncuff boundary rule: restraints off inside custody keep the
        // prisoner; outside custody mark them fugitive.
        this.custody.onRestraintReleased(prison::onUncuffed);
        this.fines = new com.dwurdy.straja.application.service.FineService(ctx, players, audit, prison);
        this.fines.useDebt(this.debt);
        this.complaints = new com.dwurdy.straja.application.service.ComplaintService(ctx, players, audit);
        this.complaints.useV2Escalation(v2ComplaintEscalation);
        this.reports = new com.dwurdy.straja.application.service.ReportService(ctx, players, audit);
        this.audiences = new com.dwurdy.straja.application.service.AudienceService(ctx, players, audit);
        this.delegation = new com.dwurdy.straja.application.service.DelegationService(
                ctx, players, audit, new SavedStores.Delegations(stores),
                v2JoinRequests, v2Promotions, audiences, reports,
                () -> v2Generators.professions(), ctx.clock());
        this.emergency = new com.dwurdy.straja.application.service.EmergencyService(ctx, players, audit);
        this.rooms = new com.dwurdy.straja.application.service.RoomService(ctx, players, audit, ctx.world());
        this.archive = new com.dwurdy.straja.application.service.ArchiveService(ctx, players, audit);
        this.identityCards = new com.dwurdy.straja.application.service.IdentityCardService(ctx, players, audit);
        this.artifactRegistry = new com.dwurdy.straja.application.service.ArtifactRegistryService(
                new SavedStores.ArtifactRegistry(stores), ctx.clock(), ids,
                ctx.policies(), players, audit);
        this.forgery = new com.dwurdy.straja.application.service.ForgeryService(
                ctx.policies(), RollSource.system(), ctx.clock(),
                artifactRegistry, players, audit);
        this.forgeryDetection = new com.dwurdy.straja.application.service.ForgeryDetectionService(
                ctx, forgery, artifactRegistry, players, audit);
        this.letters = new com.dwurdy.straja.application.service.LetterService(
                new SavedStores.Letters(stores), serverView, clock, audit);
        this.payroll = new com.dwurdy.straja.application.service.PayrollService(ctx,
                new SavedStores.Payroll(stores), players, guards, v2Settlements, letters, audit);
        this.patrolGuide = new com.dwurdy.straja.application.service.PatrolGuideService(ctx.policies());
        this.secretary = new com.dwurdy.straja.application.service.SecretaryService();
        this.migration = new com.dwurdy.straja.application.service.MigrationService(ctx, audit);
        this.formSessions = new com.dwurdy.straja.application.service.FormSessionService(clock, ids, v2Documents);
        // Runtime policy overrides: TOML-resolved baseline + persisted YAML
        // layer applied to the live policies object before services run.
        StrajaPolicies baseline = StrajaServerConfig.toPolicies();
        this.policyService = new com.dwurdy.straja.application.service.PolicyService(
                ctx, players, audit, baseline,
                new com.dwurdy.straja.adapter.out.config.YamlPolicyOverrideStore(
                        net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("straja-policies.yaml")));
        for (String failed : policyService.applyPersistedOverrides()) {
            com.dwurdy.straja.StrajaMod.LOGGER.warn(
                    Text.STRAJA_PREFIX + "Ignored malformed policy override '{}' in straja-policies.yaml", failed);
        }
        // Commissioner identity bootstrap pins the canonical UUID into the
        // authoritative server config — deliberately NOT through the policy
        // override layer (identity fields are excluded there by design).
        this.commissionerBootstrap = new com.dwurdy.straja.application.service.CommissionerBootstrapService(
                ctx, audit, StrajaServerConfig::pinCommissioner,
                StrajaServerConfig.COMMISSIONER_UUID::get);
        // Persisted policy overrides cannot re-enable Straja's generic downed
        // owner while an optional provider is present.
        OptionalModCompatibility.applyFailSafe(compatibility, policies);
        this.incidents = new com.dwurdy.straja.application.service.IncidentService(ctx, players, audit);
        this.bolos = new com.dwurdy.straja.application.service.BoloService(ctx, players, audit);
        // FUN-6: offense events become dispatch calls routed to on-duty members.
        this.dispatch = new com.dwurdy.straja.application.service.DispatchService(ctx, players, audit);
        this.dispatch.useIncidents(this.incidents);
        this.incidents.useDispatch(this.dispatch);
        this.bolos.useDispatch(this.dispatch);
        // FUN-7: manhunts ride the same pipeline — hints + decay + warrants.
        this.manhunts = new com.dwurdy.straja.application.service.ManhuntService(
                ctx, players, audit);
        this.manhunts.useDispatch(this.dispatch);
        this.manhunts.useBolos(this.bolos);
        this.prison.useManhunts(this.manhunts);
        // FUN-8: ordered camp transfers become escorted rides — dispatch
        // routes the call, custody holds the chain, manhunts take a break.
        this.transfers = new com.dwurdy.straja.application.service.TransferService(
                ctx, players, audit);
        this.transfers.useDispatch(this.dispatch);
        this.transfers.useCustody(this.custody);
        this.transfers.usePrison(this.prison);
        this.transfers.useManhunts(this.manhunts);
        this.dispatch.useTransfers(this.transfers);
        this.prison.useTransfers(this.transfers);
        this.custody.useTransferBreakGate(this.transfers::distanceBreakAllowed);
        // FUN-9: escape paths — dig progress, pick jams, bribe posts and the
        // blend cover all feed the same bounds→fugitive→manhunt funnel.
        this.escapes = new com.dwurdy.straja.application.service.EscapeService(
                ctx, players, audit);
        this.escapes.usePrison(this.prison);
        this.escapes.useCustody(this.custody);
        this.escapes.useDispatch(this.dispatch);
        this.escapes.useManhunts(this.manhunts);
        this.escapes.useRolls(RollSource.system());
        this.prison.useEscapes(this.escapes);
        // FUN-10: camp jobs, the labor-credit market, IOU favors, standing,
        // and inspection calls — the small economy behind the wire.
        this.prisonJobs = new com.dwurdy.straja.application.service.PrisonJobService(
                ctx, players, audit);
        this.prisonJobs.useDispatch(this.dispatch);
        this.escapes.useJobs(this.prisonJobs);
        // FUN-11: the parole docket — FUN-10 standing feeds eligibility,
        // FUN-1 delegation sweeps CLEAN hearings, violations re-flag wanted.
        this.parole = new com.dwurdy.straja.application.service.ParoleService(
                ctx, players, audit);
        this.parole.usePrison(this.prison);
        this.delegation.useParole(this.parole);
        this.evidence = new com.dwurdy.straja.application.service.EvidenceService(ctx, players, audit);
        this.arrestRecords = new com.dwurdy.straja.application.service.ArrestRecordService(ctx, players, audit);
        this.reputation = new com.dwurdy.straja.application.service.ReputationService(
                ctx, players, audit, incidents, bolos);
        this.reputation.useDispatch(this.dispatch);
        // LAW-007: the authoritative wanted surface — guards, checkpoints and
        // the storage watch all read wanted/escort state through one service.
        this.wanted = new com.dwurdy.straja.application.service.WantedService(
                ctx, audit, bolos, custody);
        this.custody.onRestraintApplied((officer, target) -> {
            prison.onEscortStart(officer, target);
            // LAW-007: cuffs landing calls the hunt off immediately — no
            // waiting for the next periodic aggro scan.
            wanted.onCuffed(officer, target);
            // FUN-8: an escort cuffing their prisoner takes the ride's chain.
            transfers.onCuffed(officer, target);
        });
        this.storage = new com.dwurdy.straja.application.service.StorageService(
                ctx, players, audit, bolos, prison);
        this.storage.useCustody(this.custody);
        this.storage.useWanted(this.wanted);
        this.missions.useSupply(this.storage::supply);
        this.missionBoard = new com.dwurdy.straja.application.service.MissionBoardService(ctx, players, missions);
        this.prison.useBolos(bolos);
        this.checkpoints = new com.dwurdy.straja.application.service.CheckpointService(
                ctx, audit, prison, storage, bolos, v2Personnel, custody);
        // LAW-006: camp exits confiscate repelled prisoners' banned cargo.
        this.checkpoints.useSeizure(seizure);
        this.checkpoints.useWanted(this.wanted);
        this.checkpoints.useForgeryDetection(forgeryDetection);
        // #231: state-issued bounties — civilian captures, bail-or-mines.
        this.bounties = new com.dwurdy.straja.application.service.BountyService(
                ctx, players, audit);
        this.bounties.usePrison(this.prison);
        this.bounties.useDispatch(this.dispatch);
        // DEBT-2: bail lands on the debt ledger; in-custody issue levies.
        this.bounties.useDebt(this.debt);
        // POSTER-1: the public face board — declared spots cycle active
        // bounties on display entities, swapping only while unobserved.
        this.posters = new com.dwurdy.straja.application.service.PosterService(
                ctx, bounties, audit);
        this.posters.useBoard(
                new com.dwurdy.straja.adapter.out.minecraft.MinecraftPosterBoard(server));
        // INST-3: the law records crimes without a clerk — auto-marks and
        // the state bounty sweep for unpriced wanted players.
        this.marks = new com.dwurdy.straja.application.service.MarkService(
                ctx, audit, incidents, bolos, bounties, wanted, reputation);
        // INST-4: the patrulier enforces physically with no humans on duty —
        // scan post, engage wanted, restrain, book into the nearest cell.
        this.patrols = new com.dwurdy.straja.application.service.PatrolService(
                ctx, audit, wanted, custody, prison, reputation);
        this.patrols.useDispatch(this.dispatch);
        // SURR-1: the wanted turn themselves in — debts settle, violent
        // marks book a discounted sentence, no officer required.
        this.surrenders = new com.dwurdy.straja.application.service.SurrenderService(
                ctx, audit, wanted, custody, prison, fines, bolos);
        // COR-1: corrupt guards answer to the same institution — bribe money
        // leaves a trail, reports check it, evidence writes the warrant.
        this.corruptions = new com.dwurdy.straja.application.service.CorruptionService(
                ctx, audit, players, bolos);
        this.escapes.useCorruptions(this.corruptions);
        // ITEM-1: a convicted NPC officer can't serve a player warrant —
        // the institution relieves it on the spot. A native officer is
        // dismissed outright; a bound/registered entity keeps its body but
        // loses the badge — the entity belongs to its provider.
        this.corruptions.useNpcDiscipline(uuid -> {
            boolean dismissed = false;
            try {
                var id = java.util.UUID.fromString(uuid);
                for (var level : server.getAllLevels()) {
                    var entity = level.getEntity(id);
                    if (entity instanceof com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity npc) {
                        npc.discard();
                        dismissed = true;
                    }
                }
            } catch (IllegalArgumentException ignored) {}
            try {
                if (NpcPresentationRuntime.unbindHost(uuid)) dismissed = true;
            } catch (RuntimeException ignored) {}
            try {
                if (npcs.registration(uuid) != null && npcs.remove(uuid).ok()) {
                    dismissed = true;
                }
            } catch (RuntimeException ignored) {}
            return dismissed;
        });
        // #242: guided tester protocol — scripted state beats + fake suspect.
        this.protocol = new com.dwurdy.straja.application.service.ProtocolService(
                ctx, new SavedStores.Protocol(stores), players, audit);
        this.protocol.usePrison(this.prison);
        this.protocol.useSpawner(
                new com.dwurdy.straja.adapter.out.minecraft.ProtocolActors(server));
        this.custody.useBounties(this.bounties);
        this.prison.onArrest(this.bounties::onArrested);
        this.desks = new com.dwurdy.straja.application.service.MerchantDeskService(
                ctx, players, audit);
        this.laborCamps = new com.dwurdy.straja.application.service.LaborCampService(
                ctx, players, audit);
        this.prison.useCamps(this.laborCamps);
        this.desks.useLabor(this.laborCamps, this.prison);
        this.prison.onArrest(sentence -> {
            try {
                storage.onArrested(UUID.fromString(sentence.targetUuid));
            } catch (RuntimeException ignored) {
                // Unresolvable target — the flag expires with the sentence anyway.
            }
        });
        this.guards.onRecruitmentEligibility(reputation::recruitmentAllowed);
        this.custody.onCustodyEscape((actor, target) -> {
            if (target != null) {
                reputation.recordCustodyEscape(actor, target,
                        target.uuid() + ":cut:" + ctx.clock().nowMillis());
                // FUN-6: a custody breach is an urgent call. Sentenced escapes
                // also carry a fugitive BOLO; an unsentenced escape still
                // pages the board through this route.
                try {
                    this.dispatch.raise(com.dwurdy.straja.application.service.DispatchService.SOURCE_OFFENSE,
                            target.uuid() + ":escape:" + ctx.clock().nowMillis(),
                            Tr.t("Escape from custody: %s", target.name()),
                            Tr.t("The subject left custody without authorization."),
                            target.dimension(), target.x(), target.y(), target.z(), "",
                            String.valueOf(target.uuid()), target.name(),
                            actor != null && actor.uuid() != null
                                    ? actor.uuid().toString() : String.valueOf(target.uuid()),
                            "URGENT", "ENLISTED");
                } catch (RuntimeException e) {
                    // Dispatch failure must not swallow the escape record.
                }
            }
        });
        this.expansion = new com.dwurdy.straja.application.service.RpExpansionService(
                ctx, players, incidents, bolos, evidence, arrestRecords, reputation);
        this.prison.onArrest(expansion::startArrestRecord);
        this.prison.onSentenceCompleted((sentence, reason) -> {
            expansion.finalizeArrestRecord(sentence, reason);
            PlayerGateway target = ctx.server().findPlayer(sentence.targetUuid);
            if (target != null) {
                reputation.completeSentence(target, sentence.id);
            } else {
                try {
                    reputation.completeSentence(UUID.fromString(sentence.targetUuid),
                            sentence.target, sentence.id);
                } catch (IllegalArgumentException ignored) {
                    com.dwurdy.straja.StrajaMod.LOGGER.warn(
                            Text.STRAJA_PREFIX + "Could not apply offline sentence rehabilitation for {}", sentence.id);
                }
            }
            arrestRecords.refreshLinksForSubject(sentence.targetUuid);
        });
        this.fines.onFinePaid(fine -> {
            if (fine == null) return;
            PlayerGateway target = ctx.server().findPlayer(fine.targetUuid);
            if (target != null) {
                reputation.completeFinePayment(target, fine.id);
            } else {
                try {
                    reputation.completeFinePayment(UUID.fromString(fine.targetUuid),
                            fine.target, fine.id);
                } catch (IllegalArgumentException ignored) {
                    com.dwurdy.straja.StrajaMod.LOGGER.warn(
                            Text.STRAJA_PREFIX + "Could not apply offline fine rehabilitation for {}", fine.id);
                }
            }
            arrestRecords.refreshLinksForSubject(fine.targetUuid);
        });
        this.fines.onFineRefused(task -> {
            if (task == null || task.targetUuid == null || task.targetUuid.isBlank()) return;
            PlayerGateway target = ctx.server().findPlayer(task.targetUuid);
            if (target != null) reputation.recordFineRefusal(target, task.id);
            arrestRecords.refreshLinksForSubject(task.targetUuid);
        });
        this.fines.onFineVoided((actor, fine) -> {
            if (fine == null || fine.id == null || fine.id.isBlank()) return;
            var fineData = ctx.fines().read();
            if (fineData.tasks != null) {
                for (var task : fineData.tasks) {
                    if (task != null && fine.id.equals(task.fineId)) {
                        reputation.reverseSource(actor, "FINE_REFUSAL", task.id);
                    }
                }
            }
            arrestRecords.refreshLinksForSubject(fine.targetUuid);
        });
        this.guards.onStatusChange((p, reason) -> this.missions.cancelOpenFor(p, reason));
        this.guards.onStatusChange((p, reason) -> this.rooms.releaseFor(p));
        this.guards.onStatusChange((p, reason) -> this.incidents.removeAssignments(p, reason));
        this.guards.onPromotedToGuard(p -> this.rooms.assignAutomatically(p));
        this.admin = new com.dwurdy.straja.application.service.AdminService(
                ctx, players, guards, policyService, emergency);
        this.admin.useV2Personnel(v2Personnel);
        this.adminTools = new com.dwurdy.straja.application.service.AdminToolService(
                ctx, players, npcs, guards, prison);
    }

    public static synchronized StrajaRuntime start(MinecraftServer server) {
        instance = new StrajaRuntime(server);
        com.dwurdy.straja.domain.model.IdPatterns.useTags(StrajaRuntime::hasTag);
        for (String unknown : unknownIds()) {
            com.dwurdy.straja.StrajaMod.LOGGER.warn(
                    Text.STRAJA_PREFIX + "No installed mod has the item or block in {} (straja-server.toml)", unknown);
        }
        com.dwurdy.straja.adapter.out.network.CustodyVisualSync.reset();
        com.dwurdy.straja.adapter.in.form.FormSessionBridge.install(instance.formSessions);
        instance.npcFormRouter = new com.dwurdy.straja.adapter.in.form.FormSubmissionRouter(
                instance.guards, instance.missions, instance.complaints, instance.fines,
                instance.archive, instance.reports, instance.audiences, instance.admin,
                instance.adminTools, instance.custody, instance.expansion, instance.v2Promotions,
                instance.v2JoinRequests, instance.parole);
        // This is the reusable equivalent of the original
        // instance.adminTools, instance.custody, instance.expansion)::submit
        // wiring; NPC and native forms now share the same authenticated route.
        com.dwurdy.straja.adapter.in.form.FormPayloads.setSubmissionConsumer(
                instance.npcFormRouter::submit);
        instance.logDeploymentGates();
        // Absolute custody deadlines survive a server restart. Resolve any
        // already-due canonical states before the first login/tick callback.
        instance.custody.recoverOnRestart();
        return instance;
    }

    /**
     * Deployment gates: outside local, misconfiguration that weakens identity
     * or tooling must be impossible to miss. The identity gates are also
     * enforced at the decision points (see PlayerService.isCommissioner and
     * DebugCommands.debugAllowed); this log makes residual failures visible.
     */
    private void logDeploymentGates() {
        if (policies.isLocalEnvironment()) return;
        if (policies.requireCommissionerUuidOutsideLocal && policies.commissionerUuid.isEmpty()
                && v2Personnel.commissioner() == null) {
            com.dwurdy.straja.StrajaMod.LOGGER.error(
                    Text.STRAJA_PREFIX + "DEPLOYMENT GATE FAILED: no commissioner is appointed outside a local "
                            + "environment — run /straja setup commissioner <player> or pin commissionerUuid");
        }
        if (policies.requireDebugDisabledOutsideLocal && policies.debugEnabled) {
            com.dwurdy.straja.StrajaMod.LOGGER.error(
                    Text.STRAJA_PREFIX + "DEPLOYMENT GATE FAILED: debug.enabled=true outside a local environment "
                            + "— debug commands are disabled until this is corrected");
        }
        if (policies.requireRealCoinProviderOutsideLocal && !ctx.currency().available()) {
            com.dwurdy.straja.StrajaMod.LOGGER.error(
                    Text.STRAJA_PREFIX + "DEPLOYMENT GATE FAILED: coin provider '{}' is unavailable outside a "
                            + "local environment — deposits/withdrawals will fail closed",
                    ctx.currency().name());
        }
    }

    public static synchronized void stop() {
        if (instance != null) instance.v2OutboxDispatcher.close();
        com.dwurdy.straja.adapter.out.network.CustodyVisualSync.reset();
        com.dwurdy.straja.adapter.in.form.FormSessionBridge.clear();
        com.dwurdy.straja.adapter.in.form.FormPayloads.setSubmissionConsumer(null);
        if (instance != null) instance.npcFormRouter = null;
        instance = null;
    }

    public static StrajaRuntime get() {
        return instance;
    }

    /** Presets of {@code /straja config preset}; a server adds its own in this folder. */
    public static com.dwurdy.straja.config.SettingPresets presets() {
        return new com.dwurdy.straja.config.SettingPresets(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get()
                .resolve("straja").resolve("presets"));
    }

    /** Somebody saved the file in an editor. The event comes from a file watcher's thread. */
    public static void onSettingsFileChanged(net.neoforged.fml.event.config.ModConfigEvent event) {
        StrajaRuntime runtime = instance;
        if (runtime == null || event.getConfig().getSpec() != StrajaServerConfig.SPEC
                || !StrajaServerConfig.isOwnFile()) return;
        runtime.server.execute(runtime::applySettings);
    }

    /** Takes over the settings as the file has them now. Runs on the server thread. */
    public void applySettings() {
        int adminLevel = policies.commandAdminLevel;
        int setupLevel = policies.commandSetupLevel;
        policyService.refresh(StrajaServerConfig.toPolicies());
        OptionalModCompatibility.applyFailSafe(compatibility, policies);
        if (adminLevel == policies.commandAdminLevel && setupLevel == policies.commandSetupLevel) return;
        server.getPlayerList().getPlayers()
                .forEach(com.dwurdy.straja.adapter.in.command.CommandAccess::resend);
    }

    public com.dwurdy.straja.application.service.PolicyService settings() { return policyService; }

    /** Items and blocks named in the settings that no installed mod adds, as {@code setting: id}. */
    public static java.util.List<String> unknownIds() {
        return com.dwurdy.straja.config.StrajaSettings.unknownIds(id -> {
            var key = net.minecraft.resources.ResourceLocation.tryParse(id);
            return key != null && (net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key)
                    || net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(key));
        });
    }

    /** Lets lists in the settings name item and block tags. */
    private static boolean hasTag(String tag, String id) {
        var tagId = net.minecraft.resources.ResourceLocation.tryParse(tag);
        var key = net.minecraft.resources.ResourceLocation.tryParse(id);
        if (tagId == null || key == null) return false;
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        return items.getOptional(key).map(item -> item.builtInRegistryHolder().is(
                        net.minecraft.tags.TagKey.create(items.key(), tagId))).orElse(false)
                || blocks.getOptional(key).map(block -> block.builtInRegistryHolder().is(
                        net.minecraft.tags.TagKey.create(blocks.key(), tagId))).orElse(false);
    }

    public MinecraftServer server() { return server; }
    public StrajaPolicies policies() { return policies; }
    public OptionalModCompatibility.Profile compatibility() { return compatibility; }
    public StrajaContext context() { return ctx; }
    public MinecraftServerGateway serverGateway() { return serverGateway; }
    public PlayerService players() { return players; }
    public AuditService audit() { return audit; }
    public EquipmentService equipment() { return equipment; }
    public GuardService guards() { return guards; }
    public com.dwurdy.straja.application.port.in.GuardRecruitmentUseCase guardRecruitment() { return guards; }
    public com.dwurdy.straja.application.port.in.GuardDutyUseCase guardDuty() { return guards; }
    public com.dwurdy.straja.application.port.in.ArmoryUseCase armory() { return armory; }
    public com.dwurdy.straja.application.port.in.MissionRoleplayUseCase missionRoleplay() { return missions; }
    public com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase complaintRoleplay() { return complaints; }
    public com.dwurdy.straja.application.port.in.ReportUseCase reportRoleplay() { return reports; }
    /** FUN-4 sweep access for the auto-file path (headless; not the player surface). */
    public com.dwurdy.straja.application.service.ReportService reportService() { return reports; }
    public com.dwurdy.straja.application.port.in.AudienceUseCase audienceRoleplay() { return audiences; }
    public com.dwurdy.straja.application.port.in.EmergencyUseCase emergencyRoleplay() { return emergency; }
    public com.dwurdy.straja.application.port.in.AdminRoleplayUseCase adminRoleplay() { return admin; }
    public com.dwurdy.straja.application.port.in.AdminToolsUseCase adminTools() { return adminTools; }
    public com.dwurdy.straja.application.port.in.FineRoleplayUseCase fineRoleplay() { return fines; }
    public com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase custodyRoleplay() { return custody; }
    public com.dwurdy.straja.application.service.FriskService frisks() { return frisks; }
    public com.dwurdy.straja.application.service.SurrenderService surrenders() { return surrenders; }
    public com.dwurdy.straja.application.service.CorruptionService corruptions() { return corruptions; }
    public com.dwurdy.straja.application.service.MarkService marks() { return marks; }
    public com.dwurdy.straja.application.service.PatrolService patrols() { return patrols; }
    public com.dwurdy.straja.application.port.in.PrisonRoleplayUseCase prisonRoleplay() { return prison; }
    public com.dwurdy.straja.application.port.in.RoomRoleplayUseCase roomRoleplay() { return rooms; }
    public com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase archiveRoleplay() { return archive; }
    public com.dwurdy.straja.application.port.in.IdentityCardRoleplayUseCase identityCards() { return identityCards; }
    public com.dwurdy.straja.application.service.ArtifactRegistryService artifactRegistry() { return artifactRegistry; }
    public com.dwurdy.straja.application.service.ForgeryService forgery() { return forgery; }
    public com.dwurdy.straja.application.service.ForgeryDetectionService forgeryDetection() { return forgeryDetection; }
    public com.dwurdy.straja.application.service.PatrolGuideService patrolGuide() { return patrolGuide; }
    public com.dwurdy.straja.application.service.SeizureService seizure() { return seizure; }
    public com.dwurdy.straja.application.port.in.SecretaryRoleplayUseCase secretaryRoleplay() { return secretary; }
    public com.dwurdy.straja.application.port.in.RoleplayExpansionUseCase expansionRoleplay() { return expansion; }
    public com.dwurdy.straja.application.service.RpExpansionService expansion() { return expansion; }
    public com.dwurdy.straja.application.service.IncidentService incidents() { return incidents; }
    public com.dwurdy.straja.application.service.DispatchService dispatch() { return dispatch; }
    public com.dwurdy.straja.application.service.ManhuntService manhunts() { return manhunts; }
    public com.dwurdy.straja.application.service.TransferService transfers() { return transfers; }
    public com.dwurdy.straja.application.service.EscapeService escapes() { return escapes; }
    public com.dwurdy.straja.application.service.PrisonJobService prisonJobs() { return prisonJobs; }
    public com.dwurdy.straja.application.service.ParoleService parole() { return parole; }
    public com.dwurdy.straja.application.service.BoloService bolos() { return bolos; }

    public com.dwurdy.straja.application.service.BountyService bounties() { return bounties; }
    public com.dwurdy.straja.application.service.PosterService posters() { return posters; }
    public com.dwurdy.straja.application.service.ProtocolService protocol() { return protocol; }
    public com.dwurdy.straja.application.service.StorageService storage() { return storage; }
    public com.dwurdy.straja.application.service.CheckpointService checkpoints() { return checkpoints; }
    public com.dwurdy.straja.application.service.MerchantDeskService desks() { return desks; }
    public com.dwurdy.straja.application.service.LaborCampService laborCamps() { return laborCamps; }
    public com.dwurdy.straja.application.service.WantedService wanted() { return wanted; }
    public com.dwurdy.straja.application.port.in.WantedRoleplayUseCase wantedRoleplay() { return wanted; }
    public com.dwurdy.straja.application.service.EvidenceService evidence() { return evidence; }
    public com.dwurdy.straja.application.service.ArrestRecordService arrestRecords() { return arrestRecords; }
    public com.dwurdy.straja.application.service.ReputationService reputation() { return reputation; }
    public com.dwurdy.straja.application.service.OperationRecoveryService v2Operations() { return v2Operations; }
    public com.dwurdy.straja.application.service.PersonnelService v2Personnel() { return v2Personnel; }
    public com.dwurdy.straja.application.service.AuthorizationService v2Authorization() { return v2Authorization; }
    public com.dwurdy.straja.application.service.PromotionService v2Promotions() { return v2Promotions; }
    public com.dwurdy.straja.application.service.JoinRequestService v2JoinRequests() { return v2JoinRequests; }
    public com.dwurdy.straja.application.service.DelegationService delegation() { return delegation; }
    public com.dwurdy.straja.application.service.StationService v2Stations() { return v2Stations; }

    /**
     * Assembles the install-state probes the setup checklist cannot reach on
     * its own: policies + cell count live on ctx, station health on the V2
     * service. Shared by /straja setup, /straja setup verify and the
     * commissioner login nudge so all three never disagree.
     */
    public com.dwurdy.straja.domain.model.SetupChecklist.Probes setupProbes() {
        var stationErrors = com.dwurdy.straja.domain.model.SetupChecklist.stationProblems(
                v2Stations.get("hq"), v2Stations.validateFallbacks());
        var appointed = v2Personnel.commissioner();
        return new com.dwurdy.straja.domain.model.SetupChecklist.Probes(
                ctx.policies(), ctx.prison().read().cells.size(), stationErrors,
                appointed == null ? "" : appointed.playerUuid);
    }
    public com.dwurdy.straja.application.service.DocumentService v2Documents() { return v2Documents; }
    public com.dwurdy.straja.application.service.EquipmentLedgerService v2EquipmentLedger() { return v2EquipmentLedger; }
    public com.dwurdy.straja.application.service.MobilizationService v2Mobilizations() { return v2Mobilizations; }
    public com.dwurdy.straja.application.service.CampaignService v2Campaigns() { return v2Campaigns; }
    public com.dwurdy.straja.application.service.ArmyService army() { return v2Army; }
    public com.dwurdy.straja.application.service.SettlementService v2Settlements() { return v2Settlements; }
    public com.dwurdy.straja.application.service.MissionV2Service v2Missions() { return v2Missions; }
    public com.dwurdy.straja.application.service.MissionGeneratorService v2Generators() { return v2Generators; }
    public com.dwurdy.straja.application.service.OutboxService v2Outbox() { return v2Outbox; }
    public void dispatchOutbox() {
        reconcileV2OutboxIntents();
        if (!policies.discordWebhookUrl.isBlank())
            v2OutboxDispatcher.dispatch(v2Outbox, v2DiscordGateway, 8, server::execute);
    }

    /** Runs on the server thread before the asynchronous HTTP sender. */
    private void reconcileV2OutboxIntents() {
        var intents = new java.util.ArrayList<com.dwurdy.straja.domain.model.OutboxIntent>();
        var personnelStore = v2PersonnelRepository.read();
        for (var record : personnelStore.ensureRecords().values()) {
            if (record != null && record.outboundIntents != null) intents.addAll(record.outboundIntents);
        }
        var promotionStore = v2PromotionRepository.read();
        for (var application : promotionStore.ensureApplications().values()) {
            if (application != null && application.outboundIntents != null) intents.addAll(application.outboundIntents);
        }
        var campaignStore = v2CampaignRepository.read();
        for (var campaign : campaignStore.ensureCampaigns().values()) {
            if (campaign != null && campaign.outboundIntents != null) intents.addAll(campaign.outboundIntents);
        }
        var missionStore = v2MissionRepository.read();
        if (missionStore.missions == null) return;
        for (var mission : missionStore.missions) {
            if (mission != null && mission.outboundIntents != null) intents.addAll(mission.outboundIntents);
        }
        v2Outbox.reconcile(intents);
    }
    public com.dwurdy.straja.application.service.ComplaintEscalationService v2ComplaintEscalation() { return v2ComplaintEscalation; }
    public com.dwurdy.straja.application.service.ConsistencyService v2Consistency() { return v2Consistency; }
    public long nowMillis() { return clock.nowMillis(); }
    /** Calendar-week stipend hook; entitlement is persisted before payout. */
    public void settleWeeklyStipend(PlayerGateway player) {
        if (player == null || !policies.weeklyStipendEnabled || policies.weeklyStipendAmount <= 0) return;
        var state = players.state(player);
        long required = Math.max(0, policies.weeklyStipendRequiredServiceBlocks);
        boolean eligible = state != null && !state.suspended && !state.fired && !state.resigned
                && state.rank > 0 && state.serviceBlocks >= required;
        String weekId = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(clock.nowMillis()),
                java.time.ZoneOffset.UTC).get(java.time.temporal.IsoFields.WEEK_BASED_YEAR)
                + "-W" + String.format(java.util.Locale.ROOT, "%02d",
                java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(clock.nowMillis()),
                        java.time.ZoneOffset.UTC).get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR));
        var settlement = v2Settlements.createWeeklyStipend(player.uuid().toString(), weekId,
                eligible ? "ELIGIBLE" : "INELIGIBLE", policies.weeklyStipendAmount, eligible);
        if (settlement != null && settlement.status != com.dwurdy.straja.domain.model.Settlement.SettlementStatus.PAID)
            v2Settlements.payout(settlement, player);
    }
    public void recoverV2(PlayerGateway player) {
        if (player == null) return;
        try {
            boolean configuredCommissioner = players.isConfiguredCommissioner(player);
            var legacy = ctx.players().read(player.uuid());
            var record = v2Personnel.projectLegacy(player.uuid(), legacy, player.uuid().toString());
            // The TOML pin only bootstraps — once a live appointment exists it is
            // authoritative, so a stale pin must never resurrect a second Comisar.
            if (configuredCommissioner && v2Personnel.commissioner() == null) {
                record = v2Personnel.ensureCommissioner(player.uuid().toString());
                if (!record.hasAppointment(com.dwurdy.straja.domain.model.AppointmentType.COMMISSIONER, clock.nowMillis())) {
                    v2Personnel.appointInternal(player.uuid().toString(),
                            com.dwurdy.straja.domain.model.AppointmentType.COMMISSIONER, "hq", "", null);
                }
            }
            v2Settlements.payAll(player.uuid().toString(), player);
            int pendingOperations = v2Operations.pendingFor(player.uuid().toString()).size();
            if (pendingOperations > 0) {
                com.dwurdy.straja.StrajaMod.LOGGER.info(
                        Text.STRAJA_PREFIX + "V2 recovery found {} pending operation(s) for {}", pendingOperations, player.uuid());
            }
        } catch (RuntimeException error) {
            com.dwurdy.straja.StrajaMod.LOGGER.warn(
                    Text.STRAJA_PREFIX + "V2 login projection failed closed for {}: {}", player.uuid(), error.getMessage());
        }
    }
    public com.dwurdy.straja.application.port.in.PlayerQueryUseCase playerQueries() { return players; }
    public com.dwurdy.straja.application.port.in.NpcRegistryUseCase npcRegistry() { return npcs; }
    public com.dwurdy.straja.application.service.NpcAdminService npcs() { return npcs; }
    public com.dwurdy.straja.application.service.MissionService missions() { return missions; }
    public com.dwurdy.straja.application.service.CustodyService custody() { return custody; }
    public com.dwurdy.straja.application.service.PrisonService prison() { return prison; }
    public com.dwurdy.straja.application.service.FineService fines() { return fines; }
    public com.dwurdy.straja.application.service.DebtService debt() { return debt; }
    public com.dwurdy.straja.application.service.ComplaintService complaints() { return complaints; }
    public com.dwurdy.straja.application.service.RoomService rooms() { return rooms; }
    public com.dwurdy.straja.application.service.ArchiveService archive() { return archive; }
    public com.dwurdy.straja.application.service.MigrationService migration() { return migration; }
    public com.dwurdy.straja.application.port.in.FormSessionUseCase formSessions() { return formSessions; }
    public void submitNpcForm(
            net.minecraft.server.level.ServerPlayer player,
            com.dwurdy.straja.application.port.in.FormSessionUseCase.Submission submission) {
        var router = npcFormRouter;
        if (router != null) router.submit(player, submission);
    }
    public com.dwurdy.straja.application.port.in.PolicyConfigUseCase policyConfig() { return policyService; }
    public com.dwurdy.straja.application.service.CommissionerBootstrapService commissionerBootstrap() { return commissionerBootstrap; }
    public com.dwurdy.straja.application.port.out.MutableClock clock() { return clock; }
    public com.dwurdy.straja.adapter.in.test.TestPlayerRegistry testPlayers() { return testPlayers; }
    public String bootId() { return bootId; }
}
