package com.dwurdy.straja.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.Map;

/**
 * All tunable rules, resolved at bootstrap. Domain/application code reads this
 * object only — never ForgeConfigSpec — so tests construct it directly.
 * Defaults mirror kubejs/startup_scripts/00_straja_config.js.
 */
public class StrajaPolicies {
    // identity — deliberately empty: the commissioner is selected in-world via
    // /straja setup commissioner, never shipped as a baked-in default name.
    public String commissionerName = "";
    public String commissionerUuid = "";
    public boolean requireUuid;
    public boolean allowNameFallback = true;
    public String commissionerTitle = "Commissioner";
    public String environment = "local";
    /** Active NPC presentation provider: customnpcs, desk-menu, or debug-text. */
    public String npcProviderMode = "customnpcs";
    /** Explicit second gate for the diagnostic text provider. */
    public boolean npcDebugTextEnabled = false;
    /** Brass coins a fallen officer drops — farming soldiers pays. */
    public int npcSoldierCoinsMin = 1;
    public int npcSoldierCoinsMax = 3;
    /** Experience a fallen officer yields. */
    public int npcSoldierXp = 8;
    /** Optional secret; never included in diagnostics or persisted domain data. */
    public String discordWebhookUrl = "";

    // switches for whole features; everything is on by default
    public boolean quizEnabled = true;
    public boolean manhuntEnabled = true;
    public boolean paroleEnabled = true;
    public boolean escapeDiggingEnabled = true;
    public boolean escapeLockBreakingEnabled = true;
    public boolean escapeBribesEnabled = true;
    public boolean escapeDisguiseEnabled = true;
    public boolean jobsEnabled = true;
    public boolean jobsTradeEnabled = true;
    public boolean dispatchEnabled = true;
    public boolean reportsEnabled = true;
    public boolean audiencesEnabled = true;
    public boolean delegationEnabled = true;
    public boolean armyEnabled = true;

    /** Operator level for admin and for setup commands. */
    public int commandAdminLevel = 3;
    public int commandSetupLevel = 4;

    /** 0 = units never get an operation by themselves. */
    public int armyAutoIntervalMinutes = 60;
    public int armyMusterDelayMinutes = 5;
    public int armyActiveWindowMinutes = 15;

    public double whipDamage = 1.0;
    public double whipKnockback = 1.75;
    public int nestedContainerDepth = 3;
    public double documentInspectRadius = 8.0;
    public double witnessRadius = 40.0;
    /** Officers and up: Lieutenant is the first officer rank. */
    public int bountyMinPosterRank = Rank.LIEUTENANT.level();
    public double patrolCuffRange = 2.5;
    public double patrolMeleeRange = 3.0;
    public double patrolMeleeStopHealth = 6.0;
    public int missionBoardPostingDays = 7;
    public double missionBoardReach = 8.0;
    public double resuscitationDistance = 3.0;

    // physical identity cards
    public boolean identityCardsEnabled = true;
    public int identityCardValidityDays = 30;

    // #246 artifact registry — serial-marked regulated artifacts + licensing
    public boolean artifactRegistryEnabled = true;
    public int artifactPendingHours = 24;
    public String artifactSerialPrefix = "RC-";
    /** Item ids the checkpoint scanner treats as regulated arms (M3). */
    public List<String> artifactRegulatedItemIds = new ArrayList<>(List.of());

    // #247 forging engine — unlicensed strikes roll the locked pyramid
    public boolean forgeryEnabled = true;
    /** N1..N5 weights; non-positive/malformed values fall back to the pyramid. */
    public List<Integer> forgeryTierWeights = new ArrayList<>(List.of(3, 7, 15, 30, 45));
    /** XP levels the anvil charges for a mark strike. */
    public int forgeryAnvilXpLicensed = 3;
    public int forgeryAnvilXpUnlicensed = 5;
    /** Whether document forgery requires a genuine exemplar in the template slot. */
    public boolean forgeryExemplarRequired = true;

    // #248 detection & enforcement — the keen-eye ladder + teeth
    /** Gate scanners validate carried artifact markings on every crossing. */
    public boolean artifactScanAtGates = true;

    // deployment gates
    public boolean requireRealCoinProviderOutsideLocal = true;
    public boolean requireCommissionerUuidOutsideLocal = true;
    public boolean requireDebugDisabledOutsideLocal = true;

    // timers
    public int checkpointUnlockMinutes = 5;
    public int checkpointDeadlineMinutes = 30;
    /** Minimum placed checkpoints required to start a NORMAL patrol. */
    public int patrolMinCheckpoints = 2;
    /** Laps of the route that complete a patrol (0 = endless loop). */
    public int patrolRounds = 1;
    /** Hard real-time ceiling for a NORMAL patrol; <=0 disables. */
    public int patrolMaxMinutes = 60;
    /** Upper bound on admin-defined checkpoint slots. */
    public int patrolMaxCheckpoints = 16;
    public int foodCooldownMinutes = 30;
    public int quizCooldownMinutes = 10;
    public int resignationCooldownDays = 7;
    public int resignationNoticeMinutes = 15;

    // missions
    public int missionMinMinutes = 1;
    public int missionMaxMinutes = 240;
    public int missionMaxScheduleDays = 7;
    // Reward caps scale with the announced wage table: the per-mission
    // ceiling is ~10h of Străjer duty, the pool and per-issuer-day budgets
    // ~4× that, keeping the old relative bounds under the new rates.
    public int missionMaxReward = 1280;
    public int missionMaxCopiesPerDraft = 4;
    public int missionMaxRewardPool = 5120;
    public int missionMaxRewardPerIssuerPerDay = 5120;
    public int missionMaxActivePerPlayer = 3;
    public int missionDefaultMinimumRank = 1;
    public int missionMaxAssignees = 4;
    public int missionRetentionLimit = 200;
    public boolean missionQuickCreateEnabled = true;
    public boolean missionQuickCreateLocalOnly = true;
    // §13: rewards above calculated × (1 + margin) require an explicit,
    // audited reason.
    public double missionRewardOverrideMargin = 0.25;
    /** Caps the per-participant XP (service blocks) an officer can attach to a mission. */
    public int missionMaxXpReward = 12;

    // operational incidents, whistle and dispatch
    public boolean incidentsEnabled = true;
    public int incidentCitizenReportCooldownSeconds = 60;
    public int incidentMaxActiveCitizenReports = 3;
    public int incidentDefaultExpirationSeconds = 900;
    public int incidentMaxSupportingGuards = 3;
    public int incidentMaxDescriptionLength = 240;
    public boolean whistleEnabled = true;
    public int whistleCooldownSeconds = 120;
    public double whistleSoundRadius = 32;

    // BOLO notices remain distinct from authoritative arrest tasks.
    public boolean bolosEnabled = true;
    public int boloMinimumIssuerRank = 3;
    public int boloCancellationMinimumRank = 4;
    public int boloDefaultExpirationSeconds = 3600;
    public int boloMaxReasonLength = 240;
    public int boloMaxActivePerSubject = 3;

    // search/confiscation/evidence
    public boolean evidenceEnabled = true;
    public double searchRangeBlocks = 4;
    public int evidenceMaxReasonLength = 200;

    // auto-mark (the law records crimes without a clerk)
    public boolean autoMarkKills = true;
    public boolean autoMarkWitnessOnly = false;
    public boolean autoBountyEnabled = true;
    public int autoBountyAmount = 200;
    public int autoBountyAfterHours = 0; // 0 = priced on the next sweep; >0
        // needs the mark's own TTL to outlive the grace window

    // frisk (verificare corporală — consented inventory check)
    public boolean friskEnabled = true;
    public double friskRange = 5.0;
    public int friskOfferSeconds = 30;
    public int friskCooldownSeconds = 45;

    // patrulier (the institution's physical force — no humans required)
    public boolean patrolOfficerEnabled = true;
    public double patrolPostRadius = 24.0;   // post jurisdiction
    public double patrolScanRange = 24.0;    // how far the officer notices
    public int patrolEngageCooldownSeconds = 3;

    // poster — the public face board cycling active bounties
    public boolean posterEnabled = true;
    public double posterHoldRadius = 14.0;    // a watcher inside this freezes the swap
    public int posterCycleSeconds = 15;       // cadence between faces while unobserved

    // mask — a full-face cover beats casual recognition, never close scrutiny
    public boolean maskEnabled = true;
    public double maskRecognitionRadius = 3.0; // the officer sees through this close
    public java.util.Set<String> maskItemIds = new java.util.LinkedHashSet<>(java.util.List.of(
            "minecraft:carved_pumpkin", "straja:head_sack",
            "minecraft:zombie_head", "minecraft:creeper_head",
            "minecraft:skeleton_skull", "minecraft:wither_skeleton_skull",
            "minecraft:piglin_head", "minecraft:dragon_head",
            "minecraft:player_head"));

    // cuffs
    public int cuffRequestTimeoutSeconds = 60;
    public int surrenderTimeoutSeconds = 15;
    public int cuffSlownessTicks = 40;
    public int cuffSlownessAmplifier = 0;
    public boolean cuffActionLock = true;
    public boolean hideHeldItemWhenPossible = true;
    public double cuffBreakDistance = 32;
    public int cuffBreakGraceSeconds = 10;
    public List<String> genericKeyTokens = new ArrayList<>(List.of("key", "keycard", "lockpick"));

    // restraints
    public int ropeSlownessTicks = 40;
    public int ropeSlownessAmplifier = 1;
    public int headSackBlindnessTicks = 40;
    public boolean restraintActionLock = true;

    // downed
    public boolean downedEnabled = true;
    /** Falls, mobs, lava and the like kill normally; only people knock players out. */
    public boolean downedOnlyFromPeople = true;
    /** Canonical downed deadline; downedCooldownSeconds remains a legacy alias. */
    public int downedDurationSeconds = 60;
    public int downedCooldownSeconds = 60;
    public boolean downedFreezeInPlace = true;
    public boolean downedActionLock = true;
    public int downedSlownessTicks = 40;
    public int downedSlownessAmplifier = 255;
    public double downedWakeHealthRatio = 0.5;

    // downed/custody domain contract — consumed by CustodyTransitionEngine.
    public int carryTransportDeadlineSeconds = 120;
    public int resuscitationTimeoutSeconds = 30;
    public int resuscitationProgressPercent = 100;
    public int unconsciousCustodyDurationSeconds = 120;
    public int jailDeliveryDeadlineSeconds = 300;
    public boolean jailAutomaticRevivalEnabled = true;
    public int jailAutomaticRevivalDelaySeconds = 30;
    public String secondWeaponHitBehavior = "PRESERVE_DOWNED";
    public String ordinaryDamageBehavior = "ALLOW";
    public String nonWeaponDamageBehavior = "ALLOW";
    public String exceptionalDamageBehavior = "KILL";
    public boolean criminalRopeEnabled = true;
    public boolean criminalCutterEnabled = true;
    public boolean policeCuffsEnabled = true;
    public boolean universalKeyEnabled = true;
    public boolean blackSackApplicationEnabled = true;
    public boolean blackSackRemovalEnabled = true;
    public boolean blackSackSelfRemoval = true;
    public String logoutRecoveryBehavior = "RETAIN";
    public String restartRecoveryBehavior = "RETAIN";
    public String deathRecoveryBehavior = "CLEAR_ALL";
    public String dimensionChangeRecoveryBehavior = "RELEASE_TRANSPORT";
    public String missingDestinationRecoveryBehavior = "RELEASE_TRANSPORT";

    /** Typed accessors keep adapters from interpreting raw config strings. */
    public DamageBehavior damageBehavior(DamageCategory category) {
        if (category == null) return DamageBehavior.CANCEL;
        return switch (category) {
            case SECOND_WEAPON_HIT -> parseDamage(secondWeaponHitBehavior, DamageBehavior.PRESERVE_DOWNED);
            case ORDINARY -> parseDamage(ordinaryDamageBehavior, DamageBehavior.ALLOW);
            case NON_WEAPON -> parseDamage(nonWeaponDamageBehavior, DamageBehavior.ALLOW);
            case EXCEPTIONAL -> parseDamage(exceptionalDamageBehavior, DamageBehavior.KILL);
        };
    }

    public RecoveryBehavior recoveryBehavior(RecoveryEvent event) {
        if (event == null) return RecoveryBehavior.CLEAR_ALL;
        return switch (event) {
            case LOGOUT -> parseRecovery(logoutRecoveryBehavior, RecoveryBehavior.RETAIN);
            case RESTART -> parseRecovery(restartRecoveryBehavior, RecoveryBehavior.RETAIN);
            case DEATH -> parseRecovery(deathRecoveryBehavior, RecoveryBehavior.CLEAR_ALL);
            case DIMENSION_CHANGE -> parseRecovery(dimensionChangeRecoveryBehavior,
                    RecoveryBehavior.RELEASE_TRANSPORT);
            case MISSING_DESTINATION -> parseRecovery(missingDestinationRecoveryBehavior,
                    RecoveryBehavior.RELEASE_TRANSPORT);
        };
    }

    private static DamageBehavior parseDamage(String raw, DamageBehavior fallback) {
        try {
            return DamageBehavior.valueOf(raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static RecoveryBehavior parseRecovery(String raw, RecoveryBehavior fallback) {
        try {
            return RecoveryBehavior.valueOf(raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    // arrest rewards
    public int arrestRewardMinimum = 25;
    public int arrestRewardMaximum = 1000;
    public int arrestMaxDailyPayout = 1000;
    public int arrestMinorDivider = 5;
    public int arrestAliveMultiplier = 4;
    public int arrestDeathMultiplier = 1;

    // jailer
    public String jailerName = "Straja Jailer";
    public int jailerAssaultWoundedAmount = 250;
    public int jailerAssaultKilledAmount = 500;
    public int jailerAssaultSentenceDays = 1;
    public int jailerAssaultMissionMaxAssignees = 4;
    public boolean jailerGuardImmunity = true;

    // persistent reputation, deliberately independent from rank and merit
    public boolean reputationEnabled = true;
    public int reputationMinScore = -1000;
    public int reputationMaxScore = 1000;
    public int reputationOrdinaryKillDelta = -120;
    /** Killing a restrained, downed or custody-bound player is a distinct, harsher event. */
    public int reputationRestrainedKillDelta = -250;
    public int reputationKillOnDutyGuardDelta = -200;
    public int reputationJailerKillDelta = -180;
    public int reputationJailerAssaultDelta = -60;
    public int reputationGuardExecutionDelta = -250;
    public int reputationPrisonEscapeDelta = -100;
    public int reputationCustodyEscapeDelta = -40;
    public int reputationFineRefusalDelta = -25;
    public int reputationSentenceCompletionDelta = 60;
    public int reputationPrisonTaskDelta = 5;
    public int reputationPrisonTaskCap = 25;
    public int reputationFinePaymentDelta = 10;
    public int recruitmentMinReputation = -100;
    public int lawfulHostilityWindowSeconds = 30;

    /** The jailer is damageable; guard immunity only blocks on-duty guards. */
    public boolean jailerDamageAllowed(boolean attackerOnDutyGuard) {
        return !jailerGuardImmunity || !attackerOnDutyGuard;
    }

    // salary — hourly wage keyed by legacy rank level (V1 fallback and the
    // mission/transfer pricing baseline). Defaults match the announced
    // distribution in Bronze (64 Bronze = 1 Brass): Stagiar 64 (1 Brass),
    // Străjer 128 (2), Locotenent 512 (8), Căpitan 1024 (16), Colonel 2048
    // (32). Accrued continuously at salaryGranularitySeconds with sub-coin
    // carry. V2 members resolve through {@link #salaryPerHour(CareerGrade)}
    // so rungs the level ladder cannot express (Sergent, Meseriaș, Maior)
    // keep their own announced rates.
    public Map<Integer, Integer> salaryPerHour = new LinkedHashMap<>(Map.of(
            1, 64, 2, 128, 3, 512, 4, 1024, 5, 2048));

    /** Hourly wage in Bronze per V2 career grade — the announced rates:
     *  part-time 1/2/4 Brass (64/128/256 Bronze), officers 8/16/24/32 Brass
     *  (512/1024/1536/2048 Bronze). Missing entries fall back to the legacy
     *  level-keyed {@link #salaryPerHour} at the grade's projection. */
    public Map<String, Integer> salaryPerGrade = new LinkedHashMap<>(Map.of(
            "MILITARY_TRAINEE", 64, "MILITARY_GUARD", 128, "MILITARY_SERGEANT", 256,
            "PROFESSIONAL_DAY_LABORER", 64, "PROFESSIONAL_TRADESMAN", 128, "PROFESSIONAL_MASTER", 256,
            "OFFICER_LIEUTENANT", 512, "OFFICER_CAPTAIN", 1024, "OFFICER_MAJOR", 1536,
            "OFFICER_COLONEL", 2048));

    public int salaryCommissionerPerHour = 2560;
    public int salaryGranularitySeconds = 60;
    public int serviceBlockMinutes = 10;
    public int salaryMaxPaidMinutesPerDay = 240;
    public int salaryWindowMinutes = 24 * 60;
    public int salaryActivityGraceSeconds = 900;
    public double salaryActivityMoveThreshold = 0.15;
    /** RP-friendly presence: a member who disconnects mid-shift keeps it
     *  open (wage already paused by the activity gate); if they stay
     *  offline longer than this, the shift auto-ends on their next login —
     *  earned wages stay claimable. 0 disables auto-end. */
    public int dutyAutoEndOfflineMinutes = 5;

    // V2 settlement policy. A zero amount disables the corresponding payout
    // while still allowing the authoritative entitlement to be audited.
    public boolean weeklyStipendEnabled = true;
    public long weeklyStipendAmount = 0;
    public long weeklyStipendRequiredServiceBlocks = 0;

    // Announced minimum activity ("cel puțin o dată pe săptămână"): a member
    // silent for this many days flags INACTIVE on their dossier; a declared
    // absence notice covers the window. 0 disables the flag.
    public int weeklyInactivityDays = 7;
    /** Furthest ahead an absence notice may run — longer leaves need a
     *  Comandament decision, not a self-service stamp. */
    public int absenceMaxNoticeDays = 30;
    public long mobilizationPay = 0;

    // rank display names (§2 ladder: Stagiar → Străjer enlisted, then the
    // officer corps Locotenent → Căpitan → Colonel;
    // Comisar is a personnel flag, not a ladder step)
    public Map<Integer, String> rankNames = new LinkedHashMap<>(Map.of(
            1, "Trainee", 2, "Guard", 3, "Lieutenant", 4, "Captain", 5, "Colonel"));

    // trades (Meseriași) path display names — 1=Zilier (part-time day-hand),
    // 2=Meseriaș (journeyman), 3=Maistru (master tradesman; petitions into
    // the officer corps).
    public Map<Integer, String> tradeRankNames = new LinkedHashMap<>(Map.of(
            1, "Day Laborer", 2, "Tradesman", 3, "Master"));

    /** Per-grade display overrides keyed by enum name — covers the rungs the
     *  level-keyed maps cannot express (Sergent and Maior project onto
     *  Străjer/Căpitan). Professional rungs keep their names in
     *  {@link #tradeRankNames}; seeded values are defaults, not overrides
     *  that would shadow those config surfaces. */
    public Map<String, String> gradeNames = new LinkedHashMap<>(Map.of(
            "MILITARY_SERGEANT", "Sergeant", "OFFICER_MAJOR", "Major"));

    // promotions — keyed by CareerGrade.careerStep (1–7).
    public Map<Integer, Integer> promotionServiceBlocks = new LinkedHashMap<>(Map.of(
            2, 60, 3, 120, 4, 180, 5, 240, 6, 300, 7, 360));
    /** Rank-up bonus in hours of the new rank's hourly wage, credited to
     * unpaidSalary on every effective promotion. */
    public int promotionBonusHours = 5;

    // requisition — spendable merit earned per service block, spent on armory
    // reserves and docked by punishments. Distinct from serviceBlocks, which
    // remain promotion-only.
    public int requisitionPointsPerBlock = 1;
    public int demotionServiceBlockCost = 30;
    public int suspensionRequisitionCost = 20;

    // free duty: senior ranks and the commissioner run shifts without the
    // patrol route; they earn the same hourly wage and the anti-AFK movement
    // gate is intentionally not applied to them (trusted ranks, §10).
    public int freeDutyMinRank = 3;
    /** FUN-5: ROUTE keeps the legacy checkpoint-deadline shift; FREE_BEAT
     *  keeps the route as guidance but a missed deadline never ends duty. */
    public String dutyRouteMode = "FREE_BEAT";
    /** Action bar direction and distance to the active patrol checkpoint. */
    public boolean dutyCheckpointGuide = true;
    /** FUN-5: wage multiplier while a response credit is active (accepting or
     *  joining someone else's incident grants the credit). */
    public double dutyResponseMultiplier = 2.0;
    /** FUN-5: minutes of multiplied pay granted per response participation. */
    public int dutyResponseCreditMinutes = 10;
    /** FUN-6: calls at or above this severity push to members; below it they
     *  queue on the dispatch board (ROUTINE | URGENT). */
    public String dispatchPushMinSeverity = "URGENT";
    /** FUN-6: minutes a call stays answerable at each band before widening. */
    public int dispatchCallTtlMinutes = 5;
    /** FUN-6: bound on how many on-duty members a call pushes to at once. */
    public int dispatchMaxPushTargets = 3;
    /** FUN-6: ENLISTED-band calls go to members at or below this rank level. */
    public int dispatchEnlistedMaxRank = 2;
    /** FUN-6: bound on retained terminal calls; oldest are pruned on tick. */
    public int dispatchRetentionLimit = 100;

    // FUN-7: breaks & manhunts — tamper channel, guard detection radius,
    // hint cadence/decay, hunt length, recapture penalty.
    /** Seconds of uninterrupted channel before bolt cutters open a cell. */
    public int cellTamperSeconds = 20;
    /** Seconds for the crowbar on a WEAK-tier lock (the fast cheap option). */
    public int cellTamperQuickSeconds = 8;
    /** Max distance the breaker may drift from the door mid-channel. */
    public double cellTamperRange = 4.0;
    /** Tamper fails when an on-duty guard stands within this radius. */
    public double manhuntGuardDetectRadius = 16.0;
    /** How long a broken lock stays broken before the door is usable again. */
    public int cellBrokenMinutes = 30;
    /** Minutes an active manhunt runs before cooling to standing warrants. */
    public int manhuntMinutes = 15;
    /** Seconds between hunter position hints. */
    public int manhuntHintSeconds = 30;
    /** Base hint fuzz radius in blocks — hints never pinpoint closer. */
    public int manhuntHintBaseRadius = 24;
    /** Blocks of extra fuzz per elapsed minute — hints degrade with age. */
    public double manhuntHintGrowthPerMinute = 8.0;
    /** Extra sentence days a recaptured manhunt runner serves. */
    public int manhuntRecapturePenaltyDays = 1;
    /** Bound on retained terminal hunts; oldest are pruned on tick. */
    public int manhuntRetentionLimit = 50;

    // FUN-8: transfer rides — escorted prisoner moves with risk zones.
    /** When true, ordered transfers become escorted rides instead of teleports. */
    public boolean transferRideEnabled = true;
    /** Hop shorter than this stays instant (same-station moves). */
    public double transferMinRideBlocks = 64.0;
    /** An unclaimed ride waits this long before the prisoner returns to custody. */
    public int transferEscortWaitMinutes = 10;
    /** Escorts paid per ride beyond the lead — team-mission participant cap. */
    public int transferMaxEscorts = 2;
    /** Assumed escort walking speed for the pay formula's estimated hours. */
    public double transferWalkBlocksPerHour = 15000.0;
    /** Risk multiplier on the transport reward — rides can go wrong. */
    public double transferRiskMultiplier = 2.0;
    /** Bound on retained terminal rides; oldest are pruned on tick. */
    public int transferRetentionLimit = 50;

    // FUN-9: escape paths — dig, pick, bribe, blend. Every path has a
    // preparation stage a patrol or inspection can interrupt.
    /** Swings to dig one tunnel block; each swing re-arms a cooldown. */
    public int escapeDigClicks = 12;
    /** Minimum ms between counted swings — autoclicking gains nothing. */
    public int escapeDigCooldownMs = 1_500;
    /** Block ids a prisoner can dig through inside a cell. */
    public List<String> escapeTunnelBlocks = new ArrayList<>(List.of(
            "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt",
            "minecraft:gravel", "minecraft:sand", "minecraft:clay",
            "minecraft:mud", "minecraft:suspicious_gravel"));
    /** Seconds the lockpick channel takes — faster than tools, riskier. */
    public int cellPickSeconds = 6;
    /** Percent chance a non-WEAK lock jams on a completed pick. */
    public int cellPickJamPercent = 35;
    /** Minutes a jammed lock stays jammed before the mechanism frees. */
    public int cellJammedMinutes = 20;
    /** Minutes a picked lock stays open — shorter than a broken lock. */
    public int cellPickOpenMinutes = 8;
    /** Default price a declared corruptible post charges to look away. */
    public int bribePostPrice = 64;
    /** Reach of a bribe offer to a player guard / a declared post. */
    public double bribeRadius = 6.0;
    /** Seconds a bribed post unlocks the payer's cell door for. */
    public int bribeDoorOpenSeconds = 90;
    /** Offer expires without an answer — the prisoner keeps the coins. */
    public int bribeOfferMs = 60_000;
    /** Percent of NPC officers whose trait accepts a coin bribe. */
    public int npcBribeAcceptPercent = 40;
    /** Seconds a blending prisoner walks free before the alarm fires. */
    public int blendGraceSeconds = 45;
    /** Contraband item ids confiscated on inspection or detection. */
    public List<String> contrabandItems = new ArrayList<>(List.of(
            "straja:lockpick", "straja:bolt_cutters", "straja:crowbar",
            "straja:guard_uniform"));
    /** Minutes added to the digger's sentence when a tunnel is found. */
    public int tunnelFoundPenaltyMinutes = 30;
    /** Guard inspection reach — the cell door must be this close. */
    public double inspectionRadius = 6.0;
    /** Bound on retained tunnel records; oldest discovered are pruned. */
    public int escapeRetentionLimit = 100;

    // FUN-10: prison economy — posted quota jobs, labor-credit market
    // trades between prisoners, favor IOU notes, and inspection pressure.
    /**
     * Posted job definitions —
     * {@code id|label|item:count+item:count|pay|standing|cooldownSeconds}.
     */
    public List<String> jobDefs = new ArrayList<>(List.of(
            "kitchen|Kitchen|minecraft:bread:4|6|1|600",
            "laundry|Laundry|minecraft:white_wool:2|4|1|300",
            "smithing|Smithy|minecraft:iron_ingot:3|10|2|900",
            "supply|Supply|minecraft:cobblestone:8|8|1|1200"));
    /** A market trade offer expires unanswered after this many ms. */
    public int tradeOfferMs = 60_000;
    /** Standing hit recorded against a digger whose tunnel is found. */
    public int standingTunnelPenalty = 3;
    /** Standing hit when a jammed lock is traced back to a prisoner. */
    public int standingJamPenalty = 1;
    /** Routine inspection mini-calls raised on this cadence (minutes). */
    public int inspectionCallIntervalMinutes = 20;
    /** Bound on retained job runs and settled trade ledger rows. */
    public int jobRetentionLimit = 200;

    // FUN-11: parole & appeal hearings.
    /** Minimum FUN-10 standing before a prisoner may file for a hearing. */
    public int paroleMinStanding = 50;
    /** Percent of the active sentence's active time already served. */
    public int paroleMinServedPercent = 50;
    /** Clean-record window — no escape flag inside this many hours. */
    public int paroleCleanHours = 48;
    /** Bounded victim-objection window once a hearing opens (minutes). */
    public int paroleObjectionMinutes = 5;
    /** Cooldown before a DENIED prisoner may refile (hours). */
    public int paroleRefusalCooldownHours = 24;
    /** Parole window length — the parolee stays marked until it ends (hours). */
    public int paroleLengthHours = 72;
    /** Check-in cadence — a missed deadline flags the parolee wanted (hours). */
    public int paroleCheckInHours = 12;
    /** Labor-account bail a CONDITIONAL outcome demands (0 = free release). */
    public int paroleBailAmount = 100;
    /** Conditional settlement window (hours) before the hearing lapses. */
    public int paroleConditionalHours = 24;

    public int nativeFactionMaxLength = 40;

    // §11: activity reports — a reporting interval runs per member; overdue
    // reports optionally block duty start at the Secretary.
    public int reportIntervalDays = 7;
    public boolean reportBlockDutyWhenOverdue = false;
    /** FUN-4: the institution files a ledger-drafted AUTO_FILED report for
     *  members whose reporting deadline passed unsigned. */
    public boolean reportsAutoFileOverdue = true;
    // §12: Comisar notifications for new audience requests are coalesced —
    // at most one tell per cooldown window regardless of request count.
    public int audienceNotifyCooldownSeconds = 60;

    // Delegation: the engine sweeps pending request queues at this cadence;
    // the default timeout-presumption window applies when a queue's policy
    // does not set its own.
    public int delegationSweepSeconds = 10;
    public int delegationTimeoutHours = 48;

    // §4: bracketed rank prefix on chat / TAB / nameplate — per-surface flags;
    // the composition uses the configurable rank display names.
    public boolean rankPrefixChat = true;
    public boolean rankPrefixTab = true;
    public boolean rankPrefixNameplate = false;
    public String commissionerPrefix = "Commissioner";

    // §7: normal shifts start and end at the Secretary — the player's
    // scoreboard team is captured on duty start, the operational Straja team
    // is applied, and the captured team is restored on duty end.
    public int secretaryRadiusBlocks = 8;
    public boolean captureDutyFaction = true;
    public String strajaTeamName = "Straja";

    // §25 emergency system: a TTL-bound urgency call and a sustained
    // emergency mode that multiplies hourly wages and requires extra
    // patrol rounds per shift.
    public int emergencyUrgencyTtlMinutes = 60;
    public double emergencyPayMultiplier = 2.0;
    public double emergencyMaxPayMultiplier = 5.0;
    public int emergencyPatrolRounds = 2;
    public int emergencyMaxPatrolRounds = 10;

    // quiz — admission exam: fixed-order questions, pass needs quizPassThreshold
    // correct answers out of the whole bank (default 5/6); a failed attempt
    // triggers quizCooldownMinutes and the next try restarts from question one.
    public int quizPassThreshold = 5;
    public List<QuizQuestion> quiz = new ArrayList<>(List.of(
            new QuizQuestion("comisar", 0,
                    "Who leads Straja? a) the secretary b) the commissioner c) the jailer",
                    List.of("the commissioner", "commissioner", "b")),
            new QuizQuestion("tura", 0,
                    "Who do you report to when you start your shift? a) the armorer b) the jailer c) the secretary",
                    List.of("secretary", "at the secretary", "secretariat", "c")),
            new QuizQuestion("checkpoint", 0,
                    "Where do you spend your shift? a) at the checkpoints b) in a cell c) at home",
                    List.of("at the checkpoint", "checkpoint", "a")),
            new QuizQuestion("uniforma", 0,
                    "What do you wear during your shift? a) civilian clothes b) the uniform c) nothing special",
                    List.of("uniform", "the uniform", "b")),
            new QuizQuestion("ordine", 0,
                    "Do you follow the orders of the officers and the commissioner? a) yes b) only when they suit me c) no",
                    List.of("yes", "a")),
            new QuizQuestion("raport", 0,
                    "Who gets your report at the end of a shift? a) nobody b) the prisoners c) the commissioner",
                    List.of("to the commissioner", "commissioner", "c"))));
    public List<QuizQuestion> trainingQuiz = new ArrayList<>(List.of(
            new QuizQuestion("junior_fines_standard", 1,
                    "How do you set the amount of a fine? a) as much as I like b) by the standard rate c) whatever the person carries",
                    List.of("standard rate", "standard", "standard amount", "b")),
            new QuizQuestion("junior_fines_reception", 1,
                    "Where is a fine paid? a) in the hand of the guard b) at the armorer c) at the reception",
                    List.of("receptionist", "the receptionist", "reception", "c")),
            new QuizQuestion("guard_cuffs_consent", 2,
                    "What comes before normal cuffing? a) the consent of the person b) a blow c) a fine",
                    List.of("consent", "the consent", "acceptance", "a")),
            new QuizQuestion("guard_arrest_process", 2,
                    "What do you need before an arrest? a) a suspicion b) a mission or a warrant c) nothing",
                    List.of("mission", "warrant", "mission or warrant", "b")),
            new QuizQuestion("senior_orders_lower", 3,
                    "What does a Lieutenant do with a complaint? a) investigates it b) throws it away c) sells it",
                    List.of("investigate", "investigates", "investigation", "a"))));

    // trainer
    public String trainingManualItem = "straja:training_manual";

    // coins — tierRatio ladder (default 64:1 per docs/gameplay-decisions.md §10).
    // Bronze → Brass → Silver → Gold. Values are Bronze-equivalents; a custom
    // tierRatio shifts every denomination's key.
    public int coinTierRatio = 64;
    public Map<Integer, String> coinItemIds = new LinkedHashMap<>(Map.of(
            1, "straja:bronze_coin",
            64, "straja:brass_coin",
            4096, "straja:silver_coin",
            262144, "straja:gold_coin"));

    /**
     * Resolves the four coin-tier base-unit values (bronze..gold): bronze is
     * always 1; each higher tier derives from {@code tierRatio} unless an
     * explicit positive override is configured.
     */
    public static int[] coinTierValues(int tierRatio, int brassOverride, int silverOverride, int goldOverride) {
        int brass = brassOverride > 0 ? brassOverride : tierRatio;
        int silver = silverOverride > 0 ? silverOverride : coinClamped((long) brass * tierRatio);
        int gold = goldOverride > 0 ? goldOverride : coinClamped((long) silver * tierRatio);
        return new int[]{1, brass, silver, gold};
    }

    private static int coinClamped(long v) {
        return (int) Math.min(v, Integer.MAX_VALUE - 1);
    }

    // labor camps (LAW-001) — freedom price defaults; per-camp overrides on the record.
    public String laborFreedomPriceMode = "flat"; // "flat" | "fines_multiplier"
    public int laborFreedomFlatPrice = 4096;
    public double laborFreedomFineMultiplier = 2.0;

    // bounties (#231) — officer-posted contracts, civilian captures, bail-or-mines.
    public boolean bountyEnabled = true;
    public int bountyMinAmount = 64;
    public int bountyMaxAmount = 65536;
    public double bountyFineMultiplier = 2.0;
    public int bountyTtlDays = 7;
    public double bountySurrenderRadius = 8.0;
    public int bountySurrenderSeconds = 120;
    public double bountyTetherRadius = 4.5;
    public double bountyTeleportDistance = 14.0;
    public int bountyBreakGraceSeconds = 20;
    public int bountyBailWindowHours = 24;
    public String bountyDefaultCampId = "";

    // prisoner debt gate (DEBT-2, #235) — levy + release blockade. Custody
    // coins (live inventory, personal locker, pending-locker reservations)
    // settle payable fines oldest-first; a release over the threshold is
    // diverted to the default labor camp ("CAMP") or refused ("CELL").
    public boolean debtEnabled = true;
    public int debtReleaseBlockThreshold = 0;
    public String debtOnBlocked = "CAMP"; // CAMP | CELL

    // tester protocol (#242) — /straja protocol guided walkthrough. Off by
    // default: the run grants the tester officer rank and spawns a fake
    // suspect, so it is a tester-build surface only.
    public boolean protocolEnabled = false;
    public String protocolActorName = "Suspect";

    // inspection ledger retention (oldest trimmed; 0 = keep all).
    public int inspectionLedgerLimit = 20000; // prototype parity — entries embed full SNBT snapshots

    // Straja Storage — protected-zone watch + deposit routing. Watched items
    // are valued in abstract units; the defaults mirror the legacy gold table
    // but any item ids work.
    public Map<String, Integer> storageWatchedItemUnits = new LinkedHashMap<>(Map.of(
            "minecraft:gold_nugget", 1,
            "minecraft:gold_ingot", 9,
            "minecraft:gold_block", 81));
    public List<String> storageAlliedTeams = new ArrayList<>(List.of("Straja"));
    public List<String> storageExemptPlayers = new ArrayList<>(List.of());
    public boolean storageAlliesHandleGoods = true;
    public String storageHuntTeam = "Straja";
    public int storageHuntQuestId = 2035;
    public int storageFactionId = 12;
    public int storageAggroPeriodTicks = 20;
    public int storageChestPollTicks = 10;
    public int storageEnforcePeriodTicks = 200;
    public int storageSuspectRange = 8;
    public int storageAggroRange = 16;
    // Unarmed faction NPCs never fight: the aggro sweep skips them and any
    // player target they acquire (CustomNPCs retaliation) is vetoed live.
    public boolean storageUnarmedGuardsPassive = true;

    // predarea voluntară — a wanted player turns themselves in: debts settle,
    // violent marks book a discounted sentence, offers re-notice on a cooldown.
    public boolean surrenderEnabled = true;
    public int surrenderDiscountPercent = 25;
    public int surrenderOfferSeconds = 300;

    // corupție — a bribe leaves a money trail; a denunț checks it and the
    // evidence writes the warrant, witnessed exchanges mark on the spot.
    public boolean corruptionEnabled = true;
    public int corruptionReportCooldownSeconds = 300;
    public double corruptionWitnessRadius = 8.0;

    // food/kits/equipment — kits are permanent owned gear granted at rank-up;
    // the former per-shift lease was removed (see docs/guard-gear-*).
    public String foodItem = "minecraft:bread";
    public int foodAmount = 8;
    public Map<Integer, List<ItemSpec>> kits = defaultKits();

    // armory — the Armorer NPC shopkeeper. `armoryStock` sells rank-gated
    // gear for physical coins; `armoryReserves` prices replacement gear in
    // requisition points. Entries: {key, itemId, count, cost, minRank}.
    public List<ArmoryItem> armoryStock = new ArrayList<>(List.of(
            new ArmoryItem("baton", "straja:baton", 1, 200, 2),
            new ArmoryItem("whip", "straja:whip", 1, 200, 2),
            new ArmoryItem("cuffs", "straja:cuffs", 1, 200, 2),
            new ArmoryItem("sword_diamond", "minecraft:diamond_sword", 1, 500, 3),
            new ArmoryItem("armor_diamond", "minecraft:diamond_chestplate", 1, 800, 4)));
    public List<ArmoryItem> armoryReserves = new ArrayList<>(List.of(
            new ArmoryItem("sword", "minecraft:iron_sword", 1, 3, 1),
            new ArmoryItem("shield", "minecraft:shield", 1, 3, 1),
            new ArmoryItem("baton", "straja:baton", 1, 5, 2),
            new ArmoryItem("whip", "straja:whip", 1, 5, 2),
            new ArmoryItem("cuffs", "straja:cuffs", 1, 5, 2),
            new ArmoryItem("sword_diamond", "minecraft:diamond_sword", 1, 10, 3)));

    // envelope
    public boolean envelopeEnabled = true;
    public boolean envelopeFallbackToChat = true;
    public int envelopeMaxBodyLength = 900;

    // archive
    public boolean archiveEnabled = true;
    public boolean archiveCommissionerAlways = true;
    public int archiveMaxFoldersPerOwner = 10;
    public int archiveMaxSheetsPerFolder = 100;
    public int archiveMaxCatalogEntriesPerFolder = 200;
    public int archiveMaxTitleLength = 80;
    public int archiveMaxContentLength = 4000;
    public int archiveMaxRecipients = 8;
    public int archiveMaxCopiesPerOperation = 16;

    // rooms
    public int roomRetentionLimit = 32;
    public int roomMinInteriorX = 2;
    public int roomMinInteriorY = 3;
    public int roomMinInteriorZ = 3;
    public int roomMaxDimension = 8;
    public int roomMaxBlocks = 512;
    public boolean roomRequireSingleDoor = true;
    public int roomWaitlistRetentionDays = 30;
    public List<String> roomAllowedAccessBlocks = new ArrayList<>();

    // fines
    public boolean finesEnabled = true;
    public int fineOnlineDaysUntilEscalation = 14;
    public int minecraftDayMinutes = 20;
    public List<Integer> fineAllowedAmounts = new ArrayList<>(List.of(10, 25, 50, 100, 250, 500));
    public int fineMaxLawLength = 80;
    public int fineMaxDescriptionLength = 240;
    public boolean finePaymentRequiresReception = true;
    public boolean appealsEnabled = true;
    public int appealDecisionTimeoutRealDays = 5;
    public int appealMaxReasonLength = 240;
    public int appealMaxPerWindow = 5;
    public int appealAbuseWindowRealDays = 30;
    public int appealAbuseBlockRealDays = 7;
    public int escalationMissionMinutes = 30;
    public Map<Integer, Integer> sentenceDaysByAmount = new LinkedHashMap<>(Map.of(
            10, 1, 25, 1, 50, 1, 100, 2, 250, 2, 500, 3));

    // prison
    public boolean prisonEnabled = true;
    public int prisonRetentionLimit = 32;
    public int prisonMaxCells = 32;
    public int prisonActiveMinutesPerMinecraftDay = 20;
    public int prisonDefaultSentenceDays = 1;
    public int prisonAfkGraceSeconds = 60;
    public int prisonMaxSentenceDays = 7;
    public double prisonArrestRadius = 6;
    /** Max leash distance a cuffed escorted suspect may drift before being dragged. */
    public double escortTetherRadius = 4.5;
    /** Distance-to-escorting-officer that lets a prisoner cross a checkpoint. */
    public double escortGateBypassRadius = 3.0;
    /** Beyond this leash distance the escorted prisoner is teleported, not dragged. */
    public double escortTeleportDistance = 14.0;
    /** Personal locker chests allocated to each booked prisoner. */
    public int lockerChestsPerPrisoner = 2;

    // audit
    public boolean auditEnabled = true;
    public int auditRetentionLimit = 500;

    // complaints
    public boolean complaintsEnabled = true;
    public int complaintMaxDescriptionLength = 400;
    public int complaintMaxEvidenceLength = 400;
    public int complaintMaxActivePerComplainant = 3;
    public int complaintMaxParticipants = 4;
    public int complaintDefaultSeverity = 1;
    public Map<Integer, Integer> complaintRewardBySeverity = new LinkedHashMap<>(Map.of(1, 25, 2, 50, 3, 100, 4, 200));
    public int complaintMaxReward = 250;
    public int complaintMaxRewardPerReviewerPerDay = 1000;
    public long complaintSlaMillis = 7L * 24 * 60 * 60 * 1000;

    // debug / test
    public boolean debugEnabled = true;
    public boolean debugLocalOnly = true;
    public boolean debugRevealQuizAnswers = true;
    public boolean debugAllowGrantRank = true;
    public boolean debugAllowCommissionerOverride = true;
    public boolean testCommandsEnabled;

    public boolean isLocalEnvironment() {
        return "local".equalsIgnoreCase(environment);
    }

    public int salaryPerHour(int rank) {
        return salaryPerHour.getOrDefault(rank, 0);
    }

    /**
     * Hourly wage for a V2 career grade: {@link #salaryPerGrade} first
     * (announced per-rung rates), then the legacy level-keyed map at the
     * grade's conservative projection so an unmapped new rung still earns
     * the rung below it rather than nothing.
     */
    public int salaryPerHour(CareerGrade grade) {
        if (grade == null) return 0;
        Integer own = salaryPerGrade.get(grade.name());
        // Configs written up to 1.1.2 name the grades by their saved names.
        if (own == null) own = salaryPerGrade.get(grade.savedName());
        return own != null ? own : salaryPerHour(grade.legacyRankLevel());
    }

    /**
     * Passes every text that players read through {@code text}: titles, rank
     * and trade names, prison job labels and quiz questions. A quiz answer
     * gains its mapped form and stays accepted as configured.
     */
    public void mapTexts(UnaryOperator<String> text) {
        commissionerTitle = text.apply(commissionerTitle);
        commissionerPrefix = text.apply(commissionerPrefix);
        jailerName = text.apply(jailerName);
        protocolActorName = text.apply(protocolActorName);
        rankNames.replaceAll((level, name) -> text.apply(name));
        tradeRankNames.replaceAll((level, name) -> text.apply(name));
        gradeNames.replaceAll((grade, name) -> text.apply(name));
        jobDefs.replaceAll(job -> {
            String[] parts = job.split("\\|", 3);
            return parts.length < 3 ? job : parts[0] + "|" + text.apply(parts[1]) + "|" + parts[2];
        });
        quiz = mapQuiz(quiz, text);
        trainingQuiz = mapQuiz(trainingQuiz, text);
    }

    private static List<QuizQuestion> mapQuiz(List<QuizQuestion> questions, UnaryOperator<String> text) {
        List<QuizQuestion> mapped = new ArrayList<>();
        for (QuizQuestion item : questions) {
            var answers = new java.util.LinkedHashSet<String>();
            for (String answer : item.answers()) answers.add(text.apply(answer));
            answers.addAll(item.answers());
            mapped.add(new QuizQuestion(item.id(), item.minRank(), text.apply(item.question()),
                    List.copyOf(answers)));
        }
        return mapped;
    }

    /** Configurable display name for a rank level; falls back to the enum name. */
    public String rankName(int rank) {
        String name = rankNames.get(rank);
        return name != null && !name.isBlank() ? Tr.data(name) : Rank.of(rank).displayName();
    }

    /**
     * Display name for a V2 career grade across all tracks: {@link
     * #gradeNames} wins first (rungs the level ladder cannot express), the
     * trades (Meseriași) ladder uses {@link #tradeRankNames} keyed by
     * career step, and grades with a faithful legacy projection use {@link
     * #rankNames}; anything else falls back to the enum display name.
     */
    public String rankName(CareerGrade grade) {
        if (grade == null) return "";
        String configured = gradeNames.get(grade.name());
        if (configured != null && !configured.isBlank()) return Tr.data(configured);
        if (grade.isProfessional()) {
            return tradeRankName(grade.careerStep());
        }
        return CareerGrade.fromLegacyRank(Rank.of(grade.legacyRankLevel())) == grade
                ? rankName(grade.legacyRankLevel()) : grade.displayName();
    }

    /** Configurable display name for a trades-path level. */
    public String tradeRankName(int level) {
        String name = tradeRankNames.get(level);
        return name != null && !name.isBlank() ? Tr.data(name) : Tr.t("Tradesman");
    }

    private static Map<Integer, List<ItemSpec>> defaultKits() {
        Map<Integer, List<ItemSpec>> kits = new LinkedHashMap<>();
        kits.put(1, List.of(
                ItemSpec.of("minecraft:chainmail_helmet", 1),
                ItemSpec.of("minecraft:chainmail_chestplate", 1),
                ItemSpec.of("minecraft:chainmail_leggings", 1),
                ItemSpec.of("minecraft:chainmail_boots", 1),
                ItemSpec.of("minecraft:iron_sword", 1),
                ItemSpec.of("minecraft:shield", 1)));
        kits.put(2, List.of(
                ItemSpec.of("minecraft:iron_helmet", 1),
                ItemSpec.of("minecraft:iron_chestplate", 1),
                ItemSpec.of("minecraft:iron_leggings", 1),
                ItemSpec.of("minecraft:iron_boots", 1),
                ItemSpec.of("minecraft:iron_sword", 1),
                ItemSpec.of("minecraft:shield", 1),
                ItemSpec.of("straja:baton", 1),
                ItemSpec.of("straja:cuffs", 1)));
        kits.put(3, List.of(
                ItemSpec.of("minecraft:iron_helmet", 1),
                ItemSpec.of("minecraft:iron_chestplate", 1),
                ItemSpec.of("minecraft:iron_leggings", 1),
                ItemSpec.of("minecraft:iron_boots", 1),
                ItemSpec.of("minecraft:diamond_sword", 1),
                ItemSpec.of("minecraft:shield", 1),
                ItemSpec.of("straja:baton", 1),
                ItemSpec.of("straja:cuffs", 1)));
        kits.put(4, List.of(
                ItemSpec.of("minecraft:diamond_helmet", 1),
                ItemSpec.of("minecraft:diamond_chestplate", 1),
                ItemSpec.of("minecraft:diamond_leggings", 1),
                ItemSpec.of("minecraft:diamond_boots", 1),
                ItemSpec.of("minecraft:diamond_sword", 1),
                ItemSpec.of("minecraft:shield", 1),
                ItemSpec.of("straja:baton", 1),
                ItemSpec.of("straja:cuffs", 1)));
        return kits;
    }

    public record QuizQuestion(String id, int minRank, String question, List<String> answers) {
        public boolean accepts(String answer) {
            String normalized = plain(answer);
            // "b)" and "b." mean the same choice as "b"
            if (normalized.matches("\\w[).]")) normalized = normalized.substring(0, 1);
            for (String expected : answers) {
                // the player may read the question in another language than the server's
                for (String wording : Tr.wordings(expected)) {
                    if (plain(wording).equals(normalized)) return true;
                }
            }
            return false;
        }

        /** Lower case without accents: players often type without them. */
        private static String plain(String text) {
            return text == null ? "" : java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Armory offer: cost is Bronze coins in armoryStock, requisition points in armoryReserves. */
    public record ArmoryItem(String key, String itemId, int count, int cost, int minRank) {}

    // ------------------------------------------------------------------
    // config encoding: StrajaServerConfig serializes the same defaults through
    // these helpers and parses user entries back with them, so the file format
    // and the compiled defaults can never drift apart.
    // ------------------------------------------------------------------

    /** "key=value" integer entries; malformed entries are skipped. */
    public static Map<Integer, Integer> parseIntMap(List<? extends String> entries) {
        Map<Integer, Integer> out = new LinkedHashMap<>();
        for (String entry : entries) {
            int sep = entry.indexOf('=');
            if (sep <= 0) continue;
            try {
                out.put(Integer.parseInt(entry.substring(0, sep).trim()),
                        Integer.parseInt(entry.substring(sep + 1).trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static List<String> formatIntMap(Map<Integer, Integer> map) {
        List<String> out = new ArrayList<>();
        new java.util.TreeMap<>(map).forEach((k, v) -> out.add(k + "=" + v));
        return out;
    }

    /** "key=value" entries with string keys and integer values; malformed entries are skipped. */
    public static Map<String, Integer> parseStringIntMap(List<? extends String> entries) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String entry : entries) {
            int sep = entry.indexOf('=');
            if (sep <= 0 || entry.substring(0, sep).isBlank()) continue;
            try {
                out.put(entry.substring(0, sep).trim(),
                        Integer.parseInt(entry.substring(sep + 1).trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static List<String> formatStringIntMap(Map<String, Integer> map) {
        List<String> out = new ArrayList<>();
        new java.util.TreeMap<>(map).forEach((k, v) -> out.add(k + "=" + v));
        return out;
    }

    /** "key=value" entries with integer keys and string values (coin items); malformed entries are skipped. */
    public static Map<Integer, String> parseIntStringMap(List<? extends String> entries) {
        Map<Integer, String> out = new LinkedHashMap<>();
        for (String entry : entries) {
            int sep = entry.indexOf('=');
            if (sep <= 0 || entry.substring(sep + 1).isBlank()) continue;
            try {
                out.put(Integer.parseInt(entry.substring(0, sep).trim()),
                        entry.substring(sep + 1).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static List<String> formatIntStringMap(Map<Integer, String> map) {
        List<String> out = new ArrayList<>();
        new java.util.TreeMap<>(map).forEach((k, v) -> out.add(k + "=" + v));
        return out;
    }

    /** "key=value" entries with text on both sides; malformed entries are skipped. */
    public static Map<String, String> parseStringMap(List<? extends String> entries) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String entry : entries) {
            int sep = entry.indexOf('=');
            if (sep <= 0 || entry.substring(sep + 1).isBlank()) continue;
            out.put(entry.substring(0, sep).trim(), entry.substring(sep + 1).trim());
        }
        return out;
    }

    public static List<String> formatStringMap(Map<String, String> map) {
        List<String> out = new ArrayList<>();
        new java.util.TreeMap<>(map).forEach((k, v) -> out.add(k + "=" + v));
        return out;
    }

    /** "rank=itemId,count" kit entries; malformed entries are skipped. */
    public static Map<Integer, List<ItemSpec>> parseKits(List<? extends String> entries) {
        Map<Integer, List<ItemSpec>> out = new LinkedHashMap<>();
        for (String entry : entries) {
            int sep = entry.indexOf('=');
            if (sep <= 0) continue;
            String[] parts = entry.substring(sep + 1).split(",");
            if (parts.length < 1 || parts[0].isBlank()) continue;
            try {
                int rank = Integer.parseInt(entry.substring(0, sep).trim());
                int count = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1;
                if (count < 1) continue;
                out.computeIfAbsent(rank, r -> new ArrayList<>()).add(ItemSpec.of(parts[0].trim(), count));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static List<String> formatKits(Map<Integer, List<ItemSpec>> kits) {
        List<String> out = new ArrayList<>();
        kits.forEach((rank, items) -> items.forEach(item -> out.add(rank + "=" + item.id() + "," + item.count())));
        return out;
    }

    /** "key|itemId|count|cost|minRank" entries; malformed entries are skipped. */
    public static List<ArmoryItem> parseArmoryItems(List<? extends String> entries) {
        List<ArmoryItem> out = new ArrayList<>();
        for (String entry : entries) {
            String[] parts = entry.split("\\|", 5);
            if (parts.length < 5 || parts[0].isBlank() || parts[1].isBlank()) continue;
            try {
                int count = Integer.parseInt(parts[2].trim());
                int cost = Integer.parseInt(parts[3].trim());
                int minRank = Integer.parseInt(parts[4].trim());
                if (count < 1 || cost < 0) continue;
                out.add(new ArmoryItem(parts[0].trim(), parts[1].trim(), count, cost, minRank));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static List<String> formatArmoryItems(List<ArmoryItem> items) {
        List<String> out = new ArrayList<>();
        for (ArmoryItem item : items) {
            out.add(item.key() + "|" + item.itemId() + "|" + item.count() + "|" + item.cost() + "|" + item.minRank());
        }
        return out;
    }

    /** "id|minRank|question|answer1;answer2" entries; malformed entries are skipped. */
    public static List<QuizQuestion> parseQuiz(List<? extends String> entries) {
        List<QuizQuestion> out = new ArrayList<>();
        for (String entry : entries) {
            String[] parts = entry.split("\\|", 4);
            if (parts.length < 4 || parts[0].isBlank() || parts[2].isBlank()) continue;
            List<String> answers = new ArrayList<>();
            for (String a : parts[3].split(";")) if (!a.isBlank()) answers.add(a.trim());
            if (answers.isEmpty()) continue;
            try {
                out.add(new QuizQuestion(parts[0].trim(), Integer.parseInt(parts[1].trim()),
                        parts[2].trim(), answers));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /**
     * Config files written before 1.1.0 hold the shipped questions with the answer printed in
     * them. Those become the current question of the same id; questions of the owner stay.
     */
    public static List<QuizQuestion> modernQuiz(List<QuizQuestion> configured, List<QuizQuestion> shipped,
                                                java.util.function.Function<String, ? extends java.util.Collection<String>> wordings) {
        List<QuizQuestion> out = new ArrayList<>();
        for (var item : configured) {
            int hint = Math.max(item.question().indexOf(" (write: "), item.question().indexOf(" (scrie: "));
            var current = hint < 0 ? null : shipped.stream().filter(q -> q.id().equals(item.id())
                    && wordings.apply(q.question()).stream().anyMatch(wording ->
                            wording.startsWith(item.question().substring(0, hint)))).findFirst().orElse(null);
            if (current == null) {
                out.add(item);
                continue;
            }
            var answers = new java.util.LinkedHashSet<>(item.answers());
            answers.addAll(current.answers());
            out.add(new QuizQuestion(item.id(), item.minRank(), current.question(), List.copyOf(answers)));
        }
        return out;
    }

    public static List<String> formatQuiz(List<QuizQuestion> questions) {
        List<String> out = new ArrayList<>();
        for (var q : questions) {
            out.add(q.id() + "|" + q.minRank() + "|" + q.question() + "|" + String.join(";", q.answers()));
        }
        return out;
    }
}
