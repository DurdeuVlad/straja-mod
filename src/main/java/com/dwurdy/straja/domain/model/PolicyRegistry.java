package com.dwurdy.straja.domain.model;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Curated registry of runtime-overridable policy keys. Each key maps a stable
 * {@code section.field} path to a {@link StrajaPolicies} field plus a value
 * kind. Overrides are strict: a malformed value fails instead of silently
 * falling back, so in-game edits can never corrupt the live rule set.
 *
 * <p>Pure domain: no YAML/file types — the store handles raw strings only.
 * Identity/security fields (commissioner identity, environment, deployment
 * gates, debug/test flags) are intentionally absent: they stay TOML-pinned.</p>
 */
public final class PolicyRegistry {
    private PolicyRegistry() {}

    public enum Kind {
        INT, BOOL, DOUBLE, STRING, INT_MAP, INT_STR_MAP, INT_LIST, STRING_LIST, QUIZ, KITS, ARMORY,
        DAMAGE_BEHAVIOR, RECOVERY_BEHAVIOR
    }

    public record Key(String path, String field, Kind kind) {}

    private static final Map<String, Key> KEYS = new LinkedHashMap<>();

    /** Keys renamed in 1.2.0. Saved overrides and scripts may still hold them. */
    private static final Map<String, String> FORMER_KEYS = Map.of(
            "rank.meseriasNames", "rank.tradeRankNames",
            "rank.comisarTitle", "rank.commissionerTitle");

    /** Policy keys whose setting in the config file has another name. */
    private static final Map<String, String> BY_SETTING = Map.ofEntries(
            Map.entry("prison.cellTamperSeconds", "cell.tamperSeconds"),
            Map.entry("prison.cellTamperQuickSeconds", "cell.tamperQuickSeconds"),
            Map.entry("prison.cellTamperRange", "cell.tamperRange"),
            Map.entry("prison.cellBrokenMinutes", "cell.brokenMinutes"),
            Map.entry("detection.artifactScanAtGates", "forgery.scanAtGates"),
            Map.entry("cuffs.hideHeldItemWhenPossible", "cuffs.hideHeldItem"),
            Map.entry("jailer.assaultWoundedReward", "jailer.assaultWoundedAmount"),
            Map.entry("jailer.assaultKilledReward", "jailer.assaultKilledAmount"),
            Map.entry("merit.promotionBonusHours", "promotion.bonusHours"),
            Map.entry("merit.requisitionPointsPerBlock", "merit.requisitionPerBlock"),
            Map.entry("ranks.names", "rank.names"),
            Map.entry("ranks.meseriasNames", "rank.tradeRankNames"),
            Map.entry("ranks.prefixChat", "rank.prefix.chat"),
            Map.entry("ranks.prefixTab", "rank.prefix.tab"),
            Map.entry("ranks.prefixNameplate", "rank.prefix.nameplate"),
            Map.entry("ranks.comisarTitle", "rank.commissionerTitle"),
            Map.entry("identity.nativeFactionMaxLength", "duty.nativeFactionMaxLength"),
            Map.entry("equipment.foodItem", "economy.foodItem"),
            Map.entry("equipment.foodAmount", "economy.foodAmount"));

    /** The policy key that overrides a setting of the config file, or null. */
    public static String keyOfSetting(String setting) {
        String key = BY_SETTING.getOrDefault(setting, setting);
        return KEYS.containsKey(key) ? key : null;
    }

    /** The settings of the config file that {@link #BY_SETTING} names; a test checks that they exist. */
    static java.util.Set<String> renamedSettings() {
        return BY_SETTING.keySet();
    }

    /** The current name of a policy key; other keys come back unchanged. */
    public static String current(String path) {
        return path == null ? null : FORMER_KEYS.getOrDefault(path, path);
    }

    private static void k(String path, String field, Kind kind) {
        KEYS.put(path, new Key(path, field, kind));
    }

    static {
        // timers
        k("timers.checkpointUnlockMinutes", "checkpointUnlockMinutes", Kind.INT);
        k("timers.checkpointDeadlineMinutes", "checkpointDeadlineMinutes", Kind.INT);
        k("timers.serviceBlockMinutes", "serviceBlockMinutes", Kind.INT);
        k("timers.patrolMinCheckpoints", "patrolMinCheckpoints", Kind.INT);
        k("timers.patrolRounds", "patrolRounds", Kind.INT);
        k("timers.patrolMaxMinutes", "patrolMaxMinutes", Kind.INT);
        k("timers.patrolMaxCheckpoints", "patrolMaxCheckpoints", Kind.INT);
        k("duty.routeMode", "dutyRouteMode", Kind.STRING);
        k("duty.checkpointGuide", "dutyCheckpointGuide", Kind.BOOL);
        k("duty.responseMultiplier", "dutyResponseMultiplier", Kind.DOUBLE);
        k("duty.responseCreditMinutes", "dutyResponseCreditMinutes", Kind.INT);
        k("dispatch.pushMinSeverity", "dispatchPushMinSeverity", Kind.STRING);
        k("dispatch.callTtlMinutes", "dispatchCallTtlMinutes", Kind.INT);
        k("dispatch.maxPushTargets", "dispatchMaxPushTargets", Kind.INT);
        k("dispatch.retentionLimit", "dispatchRetentionLimit", Kind.INT);
        k("cell.tamperSeconds", "cellTamperSeconds", Kind.INT);
        k("cell.tamperQuickSeconds", "cellTamperQuickSeconds", Kind.INT);
        k("cell.tamperRange", "cellTamperRange", Kind.DOUBLE);
        k("cell.brokenMinutes", "cellBrokenMinutes", Kind.INT);
        k("manhunt.guardDetectRadius", "manhuntGuardDetectRadius", Kind.DOUBLE);
        k("manhunt.minutes", "manhuntMinutes", Kind.INT);
        k("manhunt.hintSeconds", "manhuntHintSeconds", Kind.INT);
        k("manhunt.hintBaseRadius", "manhuntHintBaseRadius", Kind.INT);
        k("manhunt.hintGrowthPerMinute", "manhuntHintGrowthPerMinute", Kind.DOUBLE);
        k("manhunt.recapturePenaltyDays", "manhuntRecapturePenaltyDays", Kind.INT);
        k("manhunt.retentionLimit", "manhuntRetentionLimit", Kind.INT);
        k("dispatch.enlistedMaxRank", "dispatchEnlistedMaxRank", Kind.INT);
        k("transfer.rideEnabled", "transferRideEnabled", Kind.BOOL);
        k("transfer.minRideBlocks", "transferMinRideBlocks", Kind.DOUBLE);
        k("transfer.escortWaitMinutes", "transferEscortWaitMinutes", Kind.INT);
        k("transfer.maxEscorts", "transferMaxEscorts", Kind.INT);
        k("transfer.walkBlocksPerHour", "transferWalkBlocksPerHour", Kind.DOUBLE);
        k("transfer.riskMultiplier", "transferRiskMultiplier", Kind.DOUBLE);
        k("transfer.retentionLimit", "transferRetentionLimit", Kind.INT);
        k("escape.digClicks", "escapeDigClicks", Kind.INT);
        k("escape.digCooldownMs", "escapeDigCooldownMs", Kind.INT);
        k("escape.cellPickSeconds", "cellPickSeconds", Kind.INT);
        k("escape.cellPickJamPercent", "cellPickJamPercent", Kind.INT);
        k("escape.cellJammedMinutes", "cellJammedMinutes", Kind.INT);
        k("escape.cellPickOpenMinutes", "cellPickOpenMinutes", Kind.INT);
        k("escape.bribePostPrice", "bribePostPrice", Kind.INT);
        k("escape.bribeRadius", "bribeRadius", Kind.DOUBLE);
        k("escape.bribeDoorOpenSeconds", "bribeDoorOpenSeconds", Kind.INT);
        k("escape.bribeOfferMs", "bribeOfferMs", Kind.INT);
        k("escape.npcBribeAcceptPercent", "npcBribeAcceptPercent", Kind.INT);
        k("escape.blendGraceSeconds", "blendGraceSeconds", Kind.INT);
        k("npc.soldierCoinsMin", "npcSoldierCoinsMin", Kind.INT);
        k("npc.soldierCoinsMax", "npcSoldierCoinsMax", Kind.INT);
        k("npc.soldierXp", "npcSoldierXp", Kind.INT);
        k("escape.tunnelFoundPenaltyMinutes", "tunnelFoundPenaltyMinutes", Kind.INT);
        k("escape.inspectionRadius", "inspectionRadius", Kind.DOUBLE);
        k("escape.retentionLimit", "escapeRetentionLimit", Kind.INT);
        k("jobs.tradeOfferMs", "tradeOfferMs", Kind.INT);
        k("jobs.standingTunnelPenalty", "standingTunnelPenalty", Kind.INT);
        k("jobs.standingJamPenalty", "standingJamPenalty", Kind.INT);
        k("jobs.inspectionCallIntervalMinutes", "inspectionCallIntervalMinutes", Kind.INT);
        k("jobs.retentionLimit", "jobRetentionLimit", Kind.INT);
        k("timers.foodCooldownMinutes", "foodCooldownMinutes", Kind.INT);
        k("timers.quizCooldownMinutes", "quizCooldownMinutes", Kind.INT);
        k("timers.resignationCooldownDays", "resignationCooldownDays", Kind.INT);
        k("timers.resignationNoticeMinutes", "resignationNoticeMinutes", Kind.INT);
        // mission
        k("mission.minMinutes", "missionMinMinutes", Kind.INT);
        k("mission.maxMinutes", "missionMaxMinutes", Kind.INT);
        k("mission.maxScheduleDays", "missionMaxScheduleDays", Kind.INT);
        k("mission.maxReward", "missionMaxReward", Kind.INT);
        k("mission.maxCopiesPerDraft", "missionMaxCopiesPerDraft", Kind.INT);
        k("mission.maxRewardPool", "missionMaxRewardPool", Kind.INT);
        k("mission.maxRewardPerIssuerPerDay", "missionMaxRewardPerIssuerPerDay", Kind.INT);
        k("mission.maxXpReward", "missionMaxXpReward", Kind.INT);
        k("mission.maxActivePerPlayer", "missionMaxActivePerPlayer", Kind.INT);
        k("mission.defaultMinimumRank", "missionDefaultMinimumRank", Kind.INT);
        k("mission.rewardOverrideMargin", "missionRewardOverrideMargin", Kind.DOUBLE);
        k("mission.maxAssignees", "missionMaxAssignees", Kind.INT);
        k("mission.retentionLimit", "missionRetentionLimit", Kind.INT);
        k("mission.quickCreateEnabled", "missionQuickCreateEnabled", Kind.BOOL);
        // incidents, whistle, BOLO and evidence
        k("incidents.enabled", "incidentsEnabled", Kind.BOOL);
        k("incidents.citizenReportCooldownSeconds", "incidentCitizenReportCooldownSeconds", Kind.INT);
        k("incidents.maxActiveCitizenReports", "incidentMaxActiveCitizenReports", Kind.INT);
        k("incidents.defaultExpirationSeconds", "incidentDefaultExpirationSeconds", Kind.INT);
        k("incidents.maxSupportingGuards", "incidentMaxSupportingGuards", Kind.INT);
        k("incidents.maxDescriptionLength", "incidentMaxDescriptionLength", Kind.INT);
        k("incidents.whistleEnabled", "whistleEnabled", Kind.BOOL);
        k("incidents.whistleCooldownSeconds", "whistleCooldownSeconds", Kind.INT);
        k("incidents.whistleSoundRadius", "whistleSoundRadius", Kind.DOUBLE);
        k("bolo.enabled", "bolosEnabled", Kind.BOOL);
        k("bolo.minimumIssuerRank", "boloMinimumIssuerRank", Kind.INT);
        k("bolo.cancellationMinimumRank", "boloCancellationMinimumRank", Kind.INT);
        k("bolo.defaultExpirationSeconds", "boloDefaultExpirationSeconds", Kind.INT);
        k("bolo.maxReasonLength", "boloMaxReasonLength", Kind.INT);
        k("bolo.maxActivePerSubject", "boloMaxActivePerSubject", Kind.INT);
        k("evidence.enabled", "evidenceEnabled", Kind.BOOL);
        k("evidence.searchRangeBlocks", "searchRangeBlocks", Kind.DOUBLE);
        k("evidence.maxReasonLength", "evidenceMaxReasonLength", Kind.INT);
        // identity cards
        k("identityCards.enabled", "identityCardsEnabled", Kind.BOOL);
        k("identityCards.validityDays", "identityCardValidityDays", Kind.INT);
        // artifact registry
        k("artifactRegistry.enabled", "artifactRegistryEnabled", Kind.BOOL);
        k("artifactRegistry.pendingMaturationHours", "artifactPendingHours", Kind.INT);
        k("artifactRegistry.serialPrefix", "artifactSerialPrefix", Kind.STRING);
        k("artifactRegistry.regulatedItemIds", "artifactRegulatedItemIds", Kind.STRING_LIST);
        // forging engine
        k("forgery.enabled", "forgeryEnabled", Kind.BOOL);
        k("forgery.tierWeights", "forgeryTierWeights", Kind.INT_LIST);
        k("forgery.anvilXpLicensed", "forgeryAnvilXpLicensed", Kind.INT);
        k("forgery.anvilXpUnlicensed", "forgeryAnvilXpUnlicensed", Kind.INT);
        k("forgery.exemplarRequired", "forgeryExemplarRequired", Kind.BOOL);
        k("forgery.scanAtGates", "artifactScanAtGates", Kind.BOOL);
        // auto-mark (institution writes its own criminal record)
        k("automark.kills", "autoMarkKills", Kind.BOOL);
        k("automark.witnessOnly", "autoMarkWitnessOnly", Kind.BOOL);
        k("automark.bountyEnabled", "autoBountyEnabled", Kind.BOOL);
        k("automark.bountyAmount", "autoBountyAmount", Kind.INT);
        k("automark.bountyAfterHours", "autoBountyAfterHours", Kind.INT);
        // frisk (verificare corporală)
        k("frisk.enabled", "friskEnabled", Kind.BOOL);
        k("frisk.range", "friskRange", Kind.DOUBLE);
        k("frisk.offerSeconds", "friskOfferSeconds", Kind.INT);
        k("frisk.cooldownSeconds", "friskCooldownSeconds", Kind.INT);
        // predare (voluntary self-surrender)
        k("surrender.enabled", "surrenderEnabled", Kind.BOOL);
        k("surrender.discountPercent", "surrenderDiscountPercent", Kind.INT);
        k("surrender.offerSeconds", "surrenderOfferSeconds", Kind.INT);
        // corupție (denunț + money trail → warrant)
        k("corruption.enabled", "corruptionEnabled", Kind.BOOL);
        k("corruption.reportCooldownSeconds", "corruptionReportCooldownSeconds", Kind.INT);
        k("corruption.witnessRadius", "corruptionWitnessRadius", Kind.DOUBLE);
        // patrulier (institutional force)
        k("patrol.enabled", "patrolOfficerEnabled", Kind.BOOL);
        k("patrol.postRadius", "patrolPostRadius", Kind.DOUBLE);
        k("patrol.scanRange", "patrolScanRange", Kind.DOUBLE);
        k("poster.enabled", "posterEnabled", Kind.BOOL);
        k("poster.holdRadius", "posterHoldRadius", Kind.DOUBLE);
        k("poster.cycleSeconds", "posterCycleSeconds", Kind.INT);
        k("mask.enabled", "maskEnabled", Kind.BOOL);
        k("mask.recognitionRadius", "maskRecognitionRadius", Kind.DOUBLE);
        k("mask.itemIds", "maskItemIds", Kind.STRING_LIST);
        k("patrol.engageCooldownSeconds", "patrolEngageCooldownSeconds", Kind.INT);
        // cuffs
        k("cuffs.requestTimeoutSeconds", "cuffRequestTimeoutSeconds", Kind.INT);
        k("cuffs.surrenderTimeoutSeconds", "surrenderTimeoutSeconds", Kind.INT);
        k("cuffs.slownessTicks", "cuffSlownessTicks", Kind.INT);
        k("cuffs.slownessAmplifier", "cuffSlownessAmplifier", Kind.INT);
        k("cuffs.actionLock", "cuffActionLock", Kind.BOOL);
        k("cuffs.hideHeldItem", "hideHeldItemWhenPossible", Kind.BOOL);
        k("cuffs.breakDistance", "cuffBreakDistance", Kind.DOUBLE);
        k("cuffs.breakGraceSeconds", "cuffBreakGraceSeconds", Kind.INT);
        k("cuffs.genericKeyTokens", "genericKeyTokens", Kind.STRING_LIST);
        // restraints
        k("restraints.ropeSlownessTicks", "ropeSlownessTicks", Kind.INT);
        k("restraints.ropeSlownessAmplifier", "ropeSlownessAmplifier", Kind.INT);
        k("restraints.headSackBlindnessTicks", "headSackBlindnessTicks", Kind.INT);
        k("restraints.actionLock", "restraintActionLock", Kind.BOOL);
        // downed
        k("downed.enabled", "downedEnabled", Kind.BOOL);
        k("downed.onlyFromPeople", "downedOnlyFromPeople", Kind.BOOL);
        k("downed.cooldownSeconds", "downedCooldownSeconds", Kind.INT);
        // Canonical DC-002 name; cooldownSeconds remains the RP-007 alias.
        k("downed.durationSeconds", "downedDurationSeconds", Kind.INT);
        k("downed.freezeInPlace", "downedFreezeInPlace", Kind.BOOL);
        k("downed.actionLock", "downedActionLock", Kind.BOOL);
        k("downed.slownessTicks", "downedSlownessTicks", Kind.INT);
        k("downed.slownessAmplifier", "downedSlownessAmplifier", Kind.INT);
        k("downed.wakeHealthRatio", "downedWakeHealthRatio", Kind.DOUBLE);
        // DC-001 custody domain contract
        k("custody.carryTransportDeadlineSeconds", "carryTransportDeadlineSeconds", Kind.INT);
        k("custody.resuscitationTimeoutSeconds", "resuscitationTimeoutSeconds", Kind.INT);
        k("custody.resuscitationProgressPercent", "resuscitationProgressPercent", Kind.INT);
        k("custody.unconsciousCustodyDurationSeconds", "unconsciousCustodyDurationSeconds", Kind.INT);
        k("custody.jailDeliveryDeadlineSeconds", "jailDeliveryDeadlineSeconds", Kind.INT);
        k("custody.jailAutomaticRevivalEnabled", "jailAutomaticRevivalEnabled", Kind.BOOL);
        k("custody.jailAutomaticRevivalDelaySeconds", "jailAutomaticRevivalDelaySeconds", Kind.INT);
        k("custody.secondWeaponHitBehavior", "secondWeaponHitBehavior", Kind.DAMAGE_BEHAVIOR);
        k("custody.ordinaryDamageBehavior", "ordinaryDamageBehavior", Kind.DAMAGE_BEHAVIOR);
        k("custody.nonWeaponDamageBehavior", "nonWeaponDamageBehavior", Kind.DAMAGE_BEHAVIOR);
        k("custody.exceptionalDamageBehavior", "exceptionalDamageBehavior", Kind.DAMAGE_BEHAVIOR);
        k("custody.criminalRopeEnabled", "criminalRopeEnabled", Kind.BOOL);
        k("custody.criminalCutterEnabled", "criminalCutterEnabled", Kind.BOOL);
        k("custody.policeCuffsEnabled", "policeCuffsEnabled", Kind.BOOL);
        k("custody.universalKeyEnabled", "universalKeyEnabled", Kind.BOOL);
        k("custody.blackSackApplicationEnabled", "blackSackApplicationEnabled", Kind.BOOL);
        k("custody.blackSackRemovalEnabled", "blackSackRemovalEnabled", Kind.BOOL);
        k("custody.blackSackSelfRemoval", "blackSackSelfRemoval", Kind.BOOL);
        k("recovery.logout", "logoutRecoveryBehavior", Kind.RECOVERY_BEHAVIOR);
        k("recovery.restart", "restartRecoveryBehavior", Kind.RECOVERY_BEHAVIOR);
        k("recovery.death", "deathRecoveryBehavior", Kind.RECOVERY_BEHAVIOR);
        k("recovery.dimensionChange", "dimensionChangeRecoveryBehavior", Kind.RECOVERY_BEHAVIOR);
        k("recovery.missingDestination", "missingDestinationRecoveryBehavior", Kind.RECOVERY_BEHAVIOR);
        // arrestRewards
        k("arrestRewards.minimum", "arrestRewardMinimum", Kind.INT);
        k("arrestRewards.maximum", "arrestRewardMaximum", Kind.INT);
        k("arrestRewards.maxDailyPayout", "arrestMaxDailyPayout", Kind.INT);
        k("arrestRewards.minorDivider", "arrestMinorDivider", Kind.INT);
        k("arrestRewards.aliveMultiplier", "arrestAliveMultiplier", Kind.INT);
        k("arrestRewards.deathMultiplier", "arrestDeathMultiplier", Kind.INT);
        // jailer
        k("jailer.name", "jailerName", Kind.STRING);
        k("jailer.assaultWoundedAmount", "jailerAssaultWoundedAmount", Kind.INT);
        k("jailer.assaultKilledAmount", "jailerAssaultKilledAmount", Kind.INT);
        k("jailer.assaultSentenceDays", "jailerAssaultSentenceDays", Kind.INT);
        k("jailer.assaultMissionMaxAssignees", "jailerAssaultMissionMaxAssignees", Kind.INT);
        k("jailer.guardImmunity", "jailerGuardImmunity", Kind.BOOL);
        // reputation
        k("reputation.enabled", "reputationEnabled", Kind.BOOL);
        k("reputation.minScore", "reputationMinScore", Kind.INT);
        k("reputation.maxScore", "reputationMaxScore", Kind.INT);
        k("reputation.ordinaryKillDelta", "reputationOrdinaryKillDelta", Kind.INT);
        k("reputation.restrainedKillDelta", "reputationRestrainedKillDelta", Kind.INT);
        k("reputation.killOnDutyGuardDelta", "reputationKillOnDutyGuardDelta", Kind.INT);
        k("reputation.jailerKillDelta", "reputationJailerKillDelta", Kind.INT);
        k("reputation.jailerAssaultDelta", "reputationJailerAssaultDelta", Kind.INT);
        k("reputation.guardExecutionDelta", "reputationGuardExecutionDelta", Kind.INT);
        k("reputation.prisonEscapeDelta", "reputationPrisonEscapeDelta", Kind.INT);
        k("reputation.custodyEscapeDelta", "reputationCustodyEscapeDelta", Kind.INT);
        k("reputation.fineRefusalDelta", "reputationFineRefusalDelta", Kind.INT);
        k("reputation.sentenceCompletionDelta", "reputationSentenceCompletionDelta", Kind.INT);
        k("reputation.prisonTaskDelta", "reputationPrisonTaskDelta", Kind.INT);
        k("reputation.prisonTaskCap", "reputationPrisonTaskCap", Kind.INT);
        k("reputation.finePaymentDelta", "reputationFinePaymentDelta", Kind.INT);
        k("reputation.recruitmentMinReputation", "recruitmentMinReputation", Kind.INT);
        k("reputation.lawfulHostilityWindowSeconds", "lawfulHostilityWindowSeconds", Kind.INT);
        // salary — hourly wage (§10)
        k("salary.perHour", "salaryPerHour", Kind.INT_MAP);
        k("salary.commissionerPerHour", "salaryCommissionerPerHour", Kind.INT);
        k("salary.granularitySeconds", "salaryGranularitySeconds", Kind.INT);
        k("salary.maxPaidMinutesPerDay", "salaryMaxPaidMinutesPerDay", Kind.INT);
        k("salary.windowMinutes", "salaryWindowMinutes", Kind.INT);
        k("salary.activityGraceSeconds", "salaryActivityGraceSeconds", Kind.INT);
        k("salary.activityMoveThreshold", "salaryActivityMoveThreshold", Kind.DOUBLE);
        // promotion
        k("promotion.serviceBlocks", "promotionServiceBlocks", Kind.INT_MAP);
        k("promotion.bonusHours", "promotionBonusHours", Kind.INT);
        // merit — spendable requisition ledger (distinct from serviceBlocks)
        k("merit.requisitionPerBlock", "requisitionPointsPerBlock", Kind.INT);
        k("merit.demotionServiceBlockCost", "demotionServiceBlockCost", Kind.INT);
        k("merit.suspensionRequisitionCost", "suspensionRequisitionCost", Kind.INT);
        // rank display names (§2: Stagiar/Străjer/Sergent/Inspector)
        k("rank.names", "rankNames", Kind.INT_STR_MAP);
        k("rank.tradeRankNames", "tradeRankNames", Kind.INT_STR_MAP);
        // §11 activity reports
        k("reports.intervalDays", "reportIntervalDays", Kind.INT);
        k("reports.blockDutyWhenOverdue", "reportBlockDutyWhenOverdue", Kind.BOOL);
        k("reports.autoFileOverdue", "reportsAutoFileOverdue", Kind.BOOL);
        k("audiences.notifyCooldownSeconds", "audienceNotifyCooldownSeconds", Kind.INT);
        // delegation engine
        k("delegation.sweepSeconds", "delegationSweepSeconds", Kind.INT);
        k("delegation.timeoutHours", "delegationTimeoutHours", Kind.INT);
        // §4 rank prefix surfaces
        k("rank.prefix.chat", "rankPrefixChat", Kind.BOOL);
        k("rank.prefix.tab", "rankPrefixTab", Kind.BOOL);
        k("rank.prefix.nameplate", "rankPrefixNameplate", Kind.BOOL);
        k("rank.commissionerTitle", "commissionerPrefix", Kind.STRING);
        // duty / faction
        k("duty.freeDutyMinRank", "freeDutyMinRank", Kind.INT);
        k("duty.nativeFactionMaxLength", "nativeFactionMaxLength", Kind.INT);
        k("duty.secretaryRadiusBlocks", "secretaryRadiusBlocks", Kind.INT);
        k("duty.captureDutyFaction", "captureDutyFaction", Kind.BOOL);
        k("duty.strajaTeamName", "strajaTeamName", Kind.STRING);
        // §25 emergency system
        k("emergency.urgencyTtlMinutes", "emergencyUrgencyTtlMinutes", Kind.INT);
        k("emergency.payMultiplier", "emergencyPayMultiplier", Kind.DOUBLE);
        k("emergency.maxPayMultiplier", "emergencyMaxPayMultiplier", Kind.DOUBLE);
        k("emergency.patrolRounds", "emergencyPatrolRounds", Kind.INT);
        k("emergency.maxPatrolRounds", "emergencyMaxPatrolRounds", Kind.INT);
        // quiz / trainer
        k("quiz.questions", "quiz", Kind.QUIZ);
        k("quiz.trainingQuestions", "trainingQuiz", Kind.QUIZ);
        k("trainer.manualItem", "trainingManualItem", Kind.STRING);
        // economy
        k("economy.coinItems", "coinItemIds", Kind.INT_STR_MAP);
        k("economy.foodItem", "foodItem", Kind.STRING);
        k("economy.foodAmount", "foodAmount", Kind.INT);
        // equipment
        k("equipment.kits", "kits", Kind.KITS);
        k("armory.stock", "armoryStock", Kind.ARMORY);
        k("armory.reserves", "armoryReserves", Kind.ARMORY);
        // envelope
        k("envelope.enabled", "envelopeEnabled", Kind.BOOL);
        k("envelope.fallbackToChat", "envelopeFallbackToChat", Kind.BOOL);
        k("envelope.maxBodyLength", "envelopeMaxBodyLength", Kind.INT);
        // archive
        k("archive.enabled", "archiveEnabled", Kind.BOOL);
        k("archive.commissionerAlways", "archiveCommissionerAlways", Kind.BOOL);
        k("archive.maxFoldersPerOwner", "archiveMaxFoldersPerOwner", Kind.INT);
        k("archive.maxSheetsPerFolder", "archiveMaxSheetsPerFolder", Kind.INT);
        k("archive.maxCatalogEntriesPerFolder", "archiveMaxCatalogEntriesPerFolder", Kind.INT);
        k("archive.maxTitleLength", "archiveMaxTitleLength", Kind.INT);
        k("archive.maxContentLength", "archiveMaxContentLength", Kind.INT);
        k("archive.maxRecipients", "archiveMaxRecipients", Kind.INT);
        k("archive.maxCopiesPerOperation", "archiveMaxCopiesPerOperation", Kind.INT);
        // rooms
        k("rooms.retentionLimit", "roomRetentionLimit", Kind.INT);
        k("rooms.minInteriorX", "roomMinInteriorX", Kind.INT);
        k("rooms.minInteriorY", "roomMinInteriorY", Kind.INT);
        k("rooms.minInteriorZ", "roomMinInteriorZ", Kind.INT);
        k("rooms.maxDimension", "roomMaxDimension", Kind.INT);
        k("rooms.maxBlocks", "roomMaxBlocks", Kind.INT);
        k("rooms.requireSingleDoor", "roomRequireSingleDoor", Kind.BOOL);
        k("rooms.waitlistRetentionDays", "roomWaitlistRetentionDays", Kind.INT);
        k("rooms.allowedAccessBlocks", "roomAllowedAccessBlocks", Kind.STRING_LIST);
        // fines
        k("fines.enabled", "finesEnabled", Kind.BOOL);
        k("fines.onlineDaysUntilEscalation", "fineOnlineDaysUntilEscalation", Kind.INT);
        k("fines.minecraftDayMinutes", "minecraftDayMinutes", Kind.INT);
        k("fines.allowedAmounts", "fineAllowedAmounts", Kind.INT_LIST);
        k("fines.maxLawLength", "fineMaxLawLength", Kind.INT);
        k("fines.maxDescriptionLength", "fineMaxDescriptionLength", Kind.INT);
        k("fines.paymentRequiresReception", "finePaymentRequiresReception", Kind.BOOL);
        k("fines.appealsEnabled", "appealsEnabled", Kind.BOOL);
        k("fines.appealDecisionTimeoutRealDays", "appealDecisionTimeoutRealDays", Kind.INT);
        k("fines.appealMaxReasonLength", "appealMaxReasonLength", Kind.INT);
        k("fines.appealMaxPerWindow", "appealMaxPerWindow", Kind.INT);
        k("fines.appealAbuseWindowRealDays", "appealAbuseWindowRealDays", Kind.INT);
        k("fines.appealAbuseBlockRealDays", "appealAbuseBlockRealDays", Kind.INT);
        k("fines.escalationMissionMinutes", "escalationMissionMinutes", Kind.INT);
        k("fines.sentenceDaysByAmount", "sentenceDaysByAmount", Kind.INT_MAP);
        // prison
        k("prison.enabled", "prisonEnabled", Kind.BOOL);
        k("prison.retentionLimit", "prisonRetentionLimit", Kind.INT);
        k("prison.maxCells", "prisonMaxCells", Kind.INT);
        k("prison.activeMinutesPerMinecraftDay", "prisonActiveMinutesPerMinecraftDay", Kind.INT);
        k("prison.defaultSentenceDays", "prisonDefaultSentenceDays", Kind.INT);
        k("prison.afkGraceSeconds", "prisonAfkGraceSeconds", Kind.INT);
        k("prison.maxSentenceDays", "prisonMaxSentenceDays", Kind.INT);
        k("prison.arrestRadius", "prisonArrestRadius", Kind.DOUBLE);
        k("prison.escortTetherRadius", "escortTetherRadius", Kind.DOUBLE);
        k("prison.escortGateBypassRadius", "escortGateBypassRadius", Kind.DOUBLE);
        k("prison.escortTeleportDistance", "escortTeleportDistance", Kind.DOUBLE);
        k("prison.lockerChestsPerPrisoner", "lockerChestsPerPrisoner", Kind.INT);
        // audit
        k("audit.enabled", "auditEnabled", Kind.BOOL);
        k("audit.retentionLimit", "auditRetentionLimit", Kind.INT);
        // complaints
        k("complaints.enabled", "complaintsEnabled", Kind.BOOL);
        k("complaints.maxDescriptionLength", "complaintMaxDescriptionLength", Kind.INT);
        k("complaints.maxEvidenceLength", "complaintMaxEvidenceLength", Kind.INT);
        k("complaints.maxActivePerComplainant", "complaintMaxActivePerComplainant", Kind.INT);
        k("complaints.maxParticipants", "complaintMaxParticipants", Kind.INT);
        k("complaints.defaultSeverity", "complaintDefaultSeverity", Kind.INT);
        k("complaints.rewardBySeverity", "complaintRewardBySeverity", Kind.INT_MAP);
        k("complaints.maxReward", "complaintMaxReward", Kind.INT);
        k("complaints.maxRewardPerReviewerPerDay", "complaintMaxRewardPerReviewerPerDay", Kind.INT);
    }

    public static Map<String, Key> keys() {
        return KEYS;
    }

    /** Applies {@code raw} to {@code policies}; strict — malformed input fails. */
    public static Result apply(StrajaPolicies policies, String path, String raw) {
        path = current(path);
        Key key = KEYS.get(path);
        if (key == null) return Result.fail("unknown_key");
        if (raw == null || raw.isBlank()) return Result.fail("empty_value");
        try {
            Field field = StrajaPolicies.class.getField(key.field());
            Object parsed = parse(key.kind(), raw.trim());
            if ("downed.cooldownSeconds".equals(path)
                    || "downed.durationSeconds".equals(path)) {
                // Keep the shipped RP-007 alias and the canonical deadline
                // policy synchronized so live overrides cannot split the two
                // adapters' timing rules.
                int seconds = (Integer) parsed;
                policies.downedCooldownSeconds = seconds;
                policies.downedDurationSeconds = seconds;
                return Result.pass();
            }
            if ("mission.maxXpReward".equals(path) && parsed instanceof Integer v && v < 0) {
                parsed = 0; // a negative cap would silently disable all mission XP
            }
            // Collections mutate in place so adapters that captured the
            // reference at bootstrap (e.g. the coin provider) see the change.
            Object current = field.get(policies);
            if (current instanceof Map<?, ?> map && parsed instanceof Map<?, ?> next) {
                @SuppressWarnings("unchecked") Map<Object, Object> m = (Map<Object, Object>) map;
                m.clear(); m.putAll(next);
            } else if (current instanceof java.util.Collection<?> list && parsed instanceof List<?> next) {
                @SuppressWarnings("unchecked") var l = (java.util.Collection<Object>) list;
                l.clear(); l.addAll(next);
            } else {
                field.set(policies, parsed);
            }
            return Result.pass();
        } catch (IllegalArgumentException | ReflectiveOperationException e) {
            return Result.fail("invalid_value");
        }
    }

    /** Formats the live value for display/persistence (empty string on error). */
    public static String read(StrajaPolicies policies, String path) {
        Key key = KEYS.get(current(path));
        if (key == null) return "";
        try {
            return format(key.kind(), StrajaPolicies.class.getField(key.field()).get(policies));
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    // ------------------------------------------------------------ encoding

    /** Splits a {@code ;}-separated entry list (structured values use ';' so ',' stays free inside entries). */
    private static List<String> entries(String raw) {
        List<String> out = new ArrayList<>();
        for (String part : raw.split(";")) {
            if (!part.isBlank()) out.add(part.trim());
        }
        return out;
    }

    private static Object parse(Kind kind, String raw) {
        switch (kind) {
            case INT -> { return Integer.parseInt(raw); }
            case DOUBLE -> { return Double.parseDouble(raw); }
            case BOOL -> {
                if ("true".equalsIgnoreCase(raw)) return true;
                if ("false".equalsIgnoreCase(raw)) return false;
                throw new IllegalArgumentException("not a boolean");
            }
            case STRING -> { return raw; }
            case DAMAGE_BEHAVIOR -> { return enumName(DamageBehavior.class, raw); }
            case RECOVERY_BEHAVIOR -> { return enumName(RecoveryBehavior.class, raw); }
            case INT_LIST -> {
                List<Integer> out = new ArrayList<>();
                for (String e : entries(raw)) out.add(Integer.parseInt(e));
                return out;
            }
            case STRING_LIST -> { return entries(raw); }
            case INT_MAP -> {
                var list = entries(raw);
                var parsed = StrajaPolicies.parseIntMap(list);
                if (parsed.size() != list.size()) throw new IllegalArgumentException("malformed entries");
                return parsed;
            }
            case INT_STR_MAP -> {
                var list = entries(raw);
                var parsed = StrajaPolicies.parseIntStringMap(list);
                if (parsed.size() != list.size()) throw new IllegalArgumentException("malformed entries");
                return parsed;
            }
            case QUIZ -> {
                // Entries are exactly 4 pipe-separated fields and answers use
                // ';' internally — so split on '|' in groups of 4 rather than
                // on the entry separator other kinds use.
                String[] fields = raw.split("\\|", -1);
                if (fields.length % 4 != 0) throw new IllegalArgumentException("malformed quiz entries");
                List<String> list = new ArrayList<>();
                for (int i = 0; i + 3 < fields.length; i += 4) {
                    list.add(fields[i] + "|" + fields[i + 1] + "|" + fields[i + 2] + "|" + fields[i + 3]);
                }
                var parsed = StrajaPolicies.parseQuiz(list);
                if (parsed.size() != list.size()) throw new IllegalArgumentException("malformed entries");
                return parsed;
            }
            case KITS -> {
                var list = entries(raw);
                var parsed = StrajaPolicies.parseKits(list);
                if (countItems(parsed) != list.size()) throw new IllegalArgumentException("malformed entries");
                return parsed;
            }
            case ARMORY -> {
                var list = entries(raw);
                var parsed = StrajaPolicies.parseArmoryItems(list);
                if (parsed.size() != list.size()) throw new IllegalArgumentException("malformed entries");
                return parsed;
            }
            default -> throw new IllegalArgumentException("unknown kind");
        }
    }

    private static <T> int countItems(Map<Integer, List<T>> map) {
        int total = 0;
        for (var list : map.values()) total += list.size();
        return total;
    }

    private static String enumName(Class<? extends Enum<?>> type, String raw) {
        for (var value : type.getEnumConstants()) {
            if (value.name().equalsIgnoreCase(raw)) return value.name();
        }
        throw new IllegalArgumentException("unknown enum value");
    }

    private static String format(Kind kind, Object value) {
        switch (kind) {
            case INT, DOUBLE, BOOL, STRING, DAMAGE_BEHAVIOR, RECOVERY_BEHAVIOR -> {
                return String.valueOf(value);
            }
            case INT_LIST, STRING_LIST -> { return ((java.util.Collection<?>) value).stream()
                    .map(String::valueOf).collect(java.util.stream.Collectors.joining(";")); }
            case INT_MAP -> { return String.join(";", StrajaPolicies.formatIntMap(castMap(value))); }
            case INT_STR_MAP -> { return String.join(";", StrajaPolicies.formatIntStringMap(castMap(value))); }
            case QUIZ -> { return String.join(";", StrajaPolicies.formatQuiz(castList(value))); }
            case KITS -> { return String.join(";", StrajaPolicies.formatKits(castMap(value))); }
            case ARMORY -> { return String.join(";", StrajaPolicies.formatArmoryItems(castList(value))); }
            default -> { return ""; }
        }
    }

    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> castMap(Object value) { return (Map<K, V>) value; }

    @SuppressWarnings("unchecked")
    private static <T> List<T> castList(Object value) { return (List<T>) value; }
}
