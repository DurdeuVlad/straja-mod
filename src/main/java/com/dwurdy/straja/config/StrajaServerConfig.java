package com.dwurdy.straja.config;

import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import java.util.ArrayList;
import java.util.List;

/**
 * Server-side configuration for Straja. Mirrors the authoritative values from
 * the reference KubeJS 00_straja_config.js. World-dependent values
 * (checkpoints, locations) live in SavedData, not here.
 */
public final class StrajaServerConfig {
    private static final SettingsBuilder B = new SettingsBuilder();

    public static final ForgeConfigSpec.ConfigValue<String> LANGUAGE;
    public static final ForgeConfigSpec.BooleanValue PLAYER_LANGUAGE;
    public static final ForgeConfigSpec.ConfigValue<String> COMMISSIONER_NAME;
    public static final ForgeConfigSpec.ConfigValue<String> COMMISSIONER_UUID;
    public static final ForgeConfigSpec.ConfigValue<String> COMMISSIONER_TITLE;
    public static final ForgeConfigSpec.IntValue NATIVE_FACTION_MAX_LENGTH;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_UUID;
    public static final ForgeConfigSpec.BooleanValue ALLOW_NAME_FALLBACK;
    public static final ForgeConfigSpec.ConfigValue<String> ENVIRONMENT;
    public static final ForgeConfigSpec.ConfigValue<String> NPC_PROVIDER_MODE;
    public static final ForgeConfigSpec.BooleanValue NPC_DEBUG_TEXT_ENABLED;
    public static final ForgeConfigSpec.IntValue NPC_SOLDIER_COINS_MIN;
    public static final ForgeConfigSpec.IntValue NPC_SOLDIER_COINS_MAX;
    public static final ForgeConfigSpec.IntValue NPC_SOLDIER_XP;
    public static final ForgeConfigSpec.BooleanValue NPC_MENUS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue NPC_DESK_PROVIDER_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_WEBHOOK_URL;

    public static final ForgeConfigSpec.IntValue CHECKPOINT_UNLOCK_MINUTES;
    public static final ForgeConfigSpec.IntValue CHECKPOINT_DEADLINE_MINUTES;
    public static final ForgeConfigSpec.IntValue PATROL_MIN_CHECKPOINTS;
    public static final ForgeConfigSpec.IntValue PATROL_ROUNDS;
    public static final ForgeConfigSpec.IntValue PATROL_MAX_MINUTES;
    public static final ForgeConfigSpec.IntValue PATROL_MAX_CHECKPOINTS;
    public static final ForgeConfigSpec.IntValue SERVICE_BLOCK_MINUTES;
    public static final ForgeConfigSpec.IntValue FOOD_COOLDOWN_MINUTES;
    public static final ForgeConfigSpec.IntValue QUIZ_COOLDOWN_MINUTES;
    public static final ForgeConfigSpec.IntValue RESIGNATION_COOLDOWN_DAYS;
    public static final ForgeConfigSpec.IntValue RESIGNATION_NOTICE_MINUTES;

    public static final ForgeConfigSpec.IntValue MISSION_MIN_MINUTES;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_MINUTES;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_SCHEDULE_DAYS;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_REWARD;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_XP_REWARD;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_COPIES_PER_DRAFT;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_REWARD_POOL;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_REWARD_PER_ISSUER_PER_DAY;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_ACTIVE_PER_PLAYER;
    public static final ForgeConfigSpec.IntValue MISSION_DEFAULT_MIN_RANK;
    public static final ForgeConfigSpec.IntValue MISSION_MAX_ASSIGNEES;
    public static final ForgeConfigSpec.IntValue MISSION_RETENTION_LIMIT;
    public static final ForgeConfigSpec.BooleanValue MISSION_QUICK_CREATE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue MISSION_QUICK_CREATE_LOCAL_ONLY;
    public static final ForgeConfigSpec.DoubleValue MISSION_REWARD_OVERRIDE_MARGIN;

    public static final ForgeConfigSpec.BooleanValue INCIDENTS_ENABLED;
    public static final ForgeConfigSpec.IntValue INCIDENT_CITIZEN_REPORT_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.IntValue INCIDENT_MAX_ACTIVE_CITIZEN_REPORTS;
    public static final ForgeConfigSpec.IntValue INCIDENT_DEFAULT_EXPIRATION_SECONDS;
    public static final ForgeConfigSpec.IntValue INCIDENT_MAX_SUPPORTING_GUARDS;
    public static final ForgeConfigSpec.IntValue INCIDENT_MAX_DESCRIPTION_LENGTH;
    public static final ForgeConfigSpec.BooleanValue WHISTLE_ENABLED;
    public static final ForgeConfigSpec.IntValue WHISTLE_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.DoubleValue WHISTLE_SOUND_RADIUS;

    public static final ForgeConfigSpec.BooleanValue BOLOS_ENABLED;
    public static final ForgeConfigSpec.IntValue BOLO_MINIMUM_ISSUER_RANK;
    public static final ForgeConfigSpec.IntValue BOLO_CANCELLATION_MINIMUM_RANK;
    public static final ForgeConfigSpec.IntValue BOLO_DEFAULT_EXPIRATION_SECONDS;
    public static final ForgeConfigSpec.IntValue BOLO_MAX_REASON_LENGTH;
    public static final ForgeConfigSpec.IntValue BOLO_MAX_ACTIVE_PER_SUBJECT;

    public static final ForgeConfigSpec.BooleanValue EVIDENCE_ENABLED;
    public static final ForgeConfigSpec.DoubleValue SEARCH_RANGE_BLOCKS;
    public static final ForgeConfigSpec.IntValue EVIDENCE_MAX_REASON_LENGTH;

    public static final ForgeConfigSpec.BooleanValue AUTO_MARK_KILLS;
    public static final ForgeConfigSpec.BooleanValue AUTO_MARK_WITNESS_ONLY;
    public static final ForgeConfigSpec.BooleanValue AUTO_BOUNTY_ENABLED;
    public static final ForgeConfigSpec.IntValue AUTO_BOUNTY_AMOUNT;
    public static final ForgeConfigSpec.IntValue AUTO_BOUNTY_AFTER_HOURS;

    public static final ForgeConfigSpec.BooleanValue FRISK_ENABLED;
    public static final ForgeConfigSpec.DoubleValue FRISK_RANGE;
    public static final ForgeConfigSpec.IntValue FRISK_OFFER_SECONDS;
    public static final ForgeConfigSpec.IntValue FRISK_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.BooleanValue PATROL_ENABLED;
    public static final ForgeConfigSpec.DoubleValue PATROL_POST_RADIUS;
    public static final ForgeConfigSpec.DoubleValue PATROL_SCAN_RANGE;
    public static final ForgeConfigSpec.IntValue PATROL_ENGAGE_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.BooleanValue POSTER_ENABLED;
    public static final ForgeConfigSpec.DoubleValue POSTER_HOLD_RADIUS;
    public static final ForgeConfigSpec.IntValue POSTER_CYCLE_SECONDS;
    public static final ForgeConfigSpec.BooleanValue MASK_ENABLED;
    public static final ForgeConfigSpec.DoubleValue MASK_RECOGNITION_RADIUS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> MASK_ITEM_IDS;
    public static final ForgeConfigSpec.BooleanValue SURRENDER_ENABLED;
    public static final ForgeConfigSpec.IntValue SURRENDER_DISCOUNT_PERCENT;
    public static final ForgeConfigSpec.IntValue SURRENDER_OFFER_SECONDS;
    public static final ForgeConfigSpec.BooleanValue CORRUPTION_ENABLED;
    public static final ForgeConfigSpec.IntValue CORRUPTION_REPORT_COOLDOWN;
    public static final ForgeConfigSpec.DoubleValue CORRUPTION_WITNESS_RADIUS;

    public static final ForgeConfigSpec.IntValue CUFF_REQUEST_TIMEOUT_SECONDS;
    public static final ForgeConfigSpec.IntValue SURRENDER_TIMEOUT_SECONDS;
    public static final ForgeConfigSpec.IntValue CUFF_SLOWNESS_TICKS;
    public static final ForgeConfigSpec.IntValue CUFF_SLOWNESS_AMPLIFIER;
    public static final ForgeConfigSpec.IntValue CUFF_BREAK_DISTANCE;
    public static final ForgeConfigSpec.IntValue CUFF_BREAK_GRACE_SECONDS;
    public static final ForgeConfigSpec.BooleanValue CUFF_ACTION_LOCK;
    public static final ForgeConfigSpec.BooleanValue HIDE_HELD_ITEM_WHEN_POSSIBLE;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> GENERIC_KEY_TOKENS;

    public static final ForgeConfigSpec.IntValue ROPE_SLOWNESS_TICKS;
    public static final ForgeConfigSpec.IntValue ROPE_SLOWNESS_AMPLIFIER;
    public static final ForgeConfigSpec.IntValue HEAD_SACK_BLINDNESS_TICKS;
    public static final ForgeConfigSpec.BooleanValue RESTRAINT_ACTION_LOCK;

    public static final ForgeConfigSpec.BooleanValue DOWNED_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DOWNED_ONLY_FROM_PEOPLE;
    public static final ForgeConfigSpec.IntValue DOWNED_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.IntValue DOWNED_SLOWNESS_TICKS;
    public static final ForgeConfigSpec.IntValue DOWNED_SLOWNESS_AMPLIFIER;
    public static final ForgeConfigSpec.DoubleValue DOWNED_WAKE_HEALTH_RATIO;
    public static final ForgeConfigSpec.BooleanValue DOWNED_FREEZE_IN_PLACE;
    public static final ForgeConfigSpec.BooleanValue DOWNED_ACTION_LOCK;

    public static final ForgeConfigSpec.IntValue CARRY_TRANSPORT_DEADLINE_SECONDS;
    public static final ForgeConfigSpec.IntValue RESUSCITATION_TIMEOUT_SECONDS;
    public static final ForgeConfigSpec.IntValue RESUSCITATION_PROGRESS_PERCENT;
    public static final ForgeConfigSpec.IntValue UNCONSCIOUS_CUSTODY_DURATION_SECONDS;
    public static final ForgeConfigSpec.IntValue JAIL_DELIVERY_DEADLINE_SECONDS;
    public static final ForgeConfigSpec.BooleanValue JAIL_AUTOMATIC_REVIVAL_ENABLED;
    public static final ForgeConfigSpec.IntValue JAIL_AUTOMATIC_REVIVAL_DELAY_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<String> SECOND_WEAPON_HIT_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> ORDINARY_DAMAGE_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> NON_WEAPON_DAMAGE_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> EXCEPTIONAL_DAMAGE_BEHAVIOR;
    public static final ForgeConfigSpec.BooleanValue CRIMINAL_ROPE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue CRIMINAL_CUTTER_ENABLED;
    public static final ForgeConfigSpec.BooleanValue POLICE_CUFFS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue UNIVERSAL_KEY_ENABLED;
    public static final ForgeConfigSpec.BooleanValue BLACK_SACK_APPLICATION_ENABLED;
    public static final ForgeConfigSpec.BooleanValue BLACK_SACK_REMOVAL_ENABLED;
    public static final ForgeConfigSpec.BooleanValue BLACK_SACK_SELF_REMOVAL;
    public static final ForgeConfigSpec.ConfigValue<String> LOGOUT_RECOVERY_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> RESTART_RECOVERY_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> DEATH_RECOVERY_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> DIMENSION_CHANGE_RECOVERY_BEHAVIOR;
    public static final ForgeConfigSpec.ConfigValue<String> MISSING_DESTINATION_RECOVERY_BEHAVIOR;

    public static final ForgeConfigSpec.IntValue ARREST_REWARD_MIN;
    public static final ForgeConfigSpec.IntValue ARREST_REWARD_MAX;
    public static final ForgeConfigSpec.IntValue ARREST_REWARD_MAX_DAILY;
    public static final ForgeConfigSpec.IntValue ARREST_MINOR_DIVIDER;
    public static final ForgeConfigSpec.IntValue ARREST_ALIVE_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue ARREST_DEATH_MULTIPLIER;

    public static final ForgeConfigSpec.ConfigValue<String> COIN_BRONZE_ITEM;
    public static final ForgeConfigSpec.ConfigValue<String> COIN_BRASS_ITEM;
    public static final ForgeConfigSpec.IntValue COIN_TIER_RATIO;
    public static final ForgeConfigSpec.IntValue COIN_BRASS_VALUE;
    public static final ForgeConfigSpec.IntValue COIN_SILVER_VALUE;
    public static final ForgeConfigSpec.IntValue COIN_GOLD_VALUE;
    public static final ForgeConfigSpec.ConfigValue<String> LABOR_FREEDOM_MODE;
    public static final ForgeConfigSpec.IntValue LABOR_FREEDOM_FLAT_PRICE;
    public static final ForgeConfigSpec.DoubleValue LABOR_FREEDOM_FINE_MULTIPLIER;
    public static final ForgeConfigSpec.BooleanValue BOUNTY_ENABLED;
    public static final ForgeConfigSpec.IntValue BOUNTY_MIN_AMOUNT;
    public static final ForgeConfigSpec.IntValue BOUNTY_MAX_AMOUNT;
    public static final ForgeConfigSpec.DoubleValue BOUNTY_FINE_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue BOUNTY_TTL_DAYS;
    public static final ForgeConfigSpec.DoubleValue BOUNTY_SURRENDER_RADIUS;
    public static final ForgeConfigSpec.IntValue BOUNTY_SURRENDER_SECONDS;
    public static final ForgeConfigSpec.DoubleValue BOUNTY_TETHER_RADIUS;
    public static final ForgeConfigSpec.DoubleValue BOUNTY_TELEPORT_DISTANCE;
    public static final ForgeConfigSpec.IntValue BOUNTY_BREAK_GRACE_SECONDS;
    public static final ForgeConfigSpec.IntValue BOUNTY_BAIL_WINDOW_HOURS;
    public static final ForgeConfigSpec.ConfigValue<String> BOUNTY_DEFAULT_CAMP;
    public static final ForgeConfigSpec.BooleanValue DEBT_ENABLED;
    public static final ForgeConfigSpec.IntValue DEBT_RELEASE_BLOCK_THRESHOLD;
    public static final ForgeConfigSpec.ConfigValue<String> DEBT_ON_BLOCKED;
    public static final ForgeConfigSpec.BooleanValue PROTOCOL_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> PROTOCOL_ACTOR_NAME;
    public static final ForgeConfigSpec.IntValue INSPECTION_LEDGER_LIMIT;
    public static final ForgeConfigSpec.ConfigValue<String> COIN_SILVER_ITEM;
    public static final ForgeConfigSpec.ConfigValue<String> COIN_GOLD_ITEM;

    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> STORAGE_WATCHED_ITEMS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> STORAGE_ALLIED_TEAMS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> STORAGE_EXEMPT_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue STORAGE_ALLIES_HANDLE_GOODS;
    public static final ForgeConfigSpec.ConfigValue<String> STORAGE_HUNT_TEAM;
    public static final ForgeConfigSpec.IntValue STORAGE_HUNT_QUEST_ID;
    public static final ForgeConfigSpec.IntValue STORAGE_FACTION_ID;
    public static final ForgeConfigSpec.IntValue STORAGE_AGGRO_PERIOD_TICKS;
    public static final ForgeConfigSpec.IntValue STORAGE_CHEST_POLL_TICKS;
    public static final ForgeConfigSpec.IntValue STORAGE_ENFORCE_PERIOD_TICKS;
    public static final ForgeConfigSpec.IntValue STORAGE_SUSPECT_RANGE;
    public static final ForgeConfigSpec.IntValue STORAGE_AGGRO_RANGE;
    public static final ForgeConfigSpec.BooleanValue STORAGE_UNARMED_GUARDS_PASSIVE;

    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SALARY_PER_HOUR;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SALARY_PER_GRADE;
    public static final ForgeConfigSpec.IntValue SALARY_COMMISSIONER_PER_HOUR;
    public static final ForgeConfigSpec.IntValue SALARY_GRANULARITY_SECONDS;
    public static final ForgeConfigSpec.IntValue SALARY_MAX_PAID_MINUTES_PER_DAY;
    public static final ForgeConfigSpec.IntValue SALARY_WINDOW_MINUTES;
    public static final ForgeConfigSpec.IntValue SALARY_ACTIVITY_GRACE_SECONDS;
    public static final ForgeConfigSpec.IntValue DUTY_AUTO_END_OFFLINE_MINUTES;
    public static final ForgeConfigSpec.DoubleValue SALARY_ACTIVITY_MOVE_THRESHOLD;
    public static final ForgeConfigSpec.BooleanValue WEEKLY_STIPEND_ENABLED;
    public static final ForgeConfigSpec.IntValue WEEKLY_STIPEND_AMOUNT;
    public static final ForgeConfigSpec.IntValue WEEKLY_STIPEND_REQUIRED_SERVICE_BLOCKS;
    public static final ForgeConfigSpec.IntValue WEEKLY_INACTIVITY_DAYS;
    public static final ForgeConfigSpec.IntValue ABSENCE_MAX_NOTICE_DAYS;
    public static final ForgeConfigSpec.IntValue MOBILIZATION_PAY;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> RANK_NAMES;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> TRADE_RANK_NAMES;
    public static final ForgeConfigSpec.BooleanValue RANK_PREFIX_CHAT;
    public static final ForgeConfigSpec.BooleanValue RANK_PREFIX_TAB;
    public static final ForgeConfigSpec.BooleanValue RANK_PREFIX_NAMEPLATE;
    public static final ForgeConfigSpec.ConfigValue<String> COMMISSIONER_PREFIX;
    public static final ForgeConfigSpec.IntValue REPORT_INTERVAL_DAYS;
    public static final ForgeConfigSpec.BooleanValue REPORT_BLOCK_DUTY_WHEN_OVERDUE;
    public static final ForgeConfigSpec.BooleanValue REPORT_AUTO_FILE_OVERDUE;
    public static final ForgeConfigSpec.IntValue AUDIENCE_NOTIFY_COOLDOWN;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> PROMOTION_SERVICE_BLOCKS;

    public static final ForgeConfigSpec.IntValue FREE_DUTY_MIN_RANK;
    public static final ForgeConfigSpec.ConfigValue<String> DUTY_ROUTE_MODE;
    public static final ForgeConfigSpec.BooleanValue DUTY_CHECKPOINT_GUIDE;
    public static final ForgeConfigSpec.DoubleValue DUTY_RESPONSE_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue DUTY_RESPONSE_CREDIT_MINUTES;
    public static final ForgeConfigSpec.ConfigValue<String> DISPATCH_PUSH_MIN_SEVERITY;
    public static final ForgeConfigSpec.IntValue DISPATCH_CALL_TTL_MINUTES;
    public static final ForgeConfigSpec.IntValue DISPATCH_MAX_PUSH_TARGETS;
    public static final ForgeConfigSpec.IntValue DISPATCH_ENLISTED_MAX_RANK;
    public static final ForgeConfigSpec.IntValue DISPATCH_RETENTION_LIMIT;
    public static final ForgeConfigSpec.IntValue SECRETARY_RADIUS_BLOCKS;
    public static final ForgeConfigSpec.BooleanValue CAPTURE_DUTY_FACTION;
    public static final ForgeConfigSpec.ConfigValue<String> STRAJA_TEAM_NAME;
    public static final ForgeConfigSpec.IntValue EMERGENCY_URGENCY_TTL;
    public static final ForgeConfigSpec.DoubleValue EMERGENCY_PAY_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue EMERGENCY_MAX_PAY_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue EMERGENCY_PATROL_ROUNDS;
    public static final ForgeConfigSpec.IntValue EMERGENCY_MAX_PATROL_ROUNDS;


    public static final ForgeConfigSpec.IntValue QUIZ_PASS_THRESHOLD;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> QUIZ_QUESTIONS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> TRAINING_QUIZ_QUESTIONS;

    public static final ForgeConfigSpec.ConfigValue<String> JAILER_NAME;
    public static final ForgeConfigSpec.BooleanValue JAILER_GUARD_IMMUNITY;
    public static final ForgeConfigSpec.IntValue JAILER_ASSAULT_WOUNDED;
    public static final ForgeConfigSpec.IntValue JAILER_ASSAULT_KILLED;
    public static final ForgeConfigSpec.IntValue JAILER_ASSAULT_SENTENCE_DAYS;
    public static final ForgeConfigSpec.IntValue JAILER_ASSAULT_MISSION_MAX_ASSIGNEES;
    public static final ForgeConfigSpec.BooleanValue REPUTATION_ENABLED;
    public static final ForgeConfigSpec.IntValue REPUTATION_MIN_SCORE;
    public static final ForgeConfigSpec.IntValue REPUTATION_MAX_SCORE;
    public static final ForgeConfigSpec.IntValue REPUTATION_ORDINARY_KILL_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_RESTRAINED_KILL_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_KILL_ON_DUTY_GUARD_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_JAILER_KILL_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_JAILER_ASSAULT_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_GUARD_EXECUTION_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_PRISON_ESCAPE_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_CUSTODY_ESCAPE_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_FINE_REFUSAL_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_SENTENCE_COMPLETION_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_PRISON_TASK_DELTA;
    public static final ForgeConfigSpec.IntValue REPUTATION_PRISON_TASK_CAP;
    public static final ForgeConfigSpec.IntValue REPUTATION_FINE_PAYMENT_DELTA;
    public static final ForgeConfigSpec.IntValue RECRUITMENT_MIN_REPUTATION;
    public static final ForgeConfigSpec.IntValue LAWFUL_HOSTILITY_WINDOW_SECONDS;

    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> KITS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> ARMORY_STOCK;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> ARMORY_RESERVES;
    public static final ForgeConfigSpec.ConfigValue<String> FOOD_ITEM;
    public static final ForgeConfigSpec.IntValue FOOD_AMOUNT;
    public static final ForgeConfigSpec.ConfigValue<String> TRAINING_MANUAL_ITEM;

    public static final ForgeConfigSpec.IntValue PROMOTION_BONUS_HOURS;
    public static final ForgeConfigSpec.IntValue REQUISITION_POINTS_PER_BLOCK;
    public static final ForgeConfigSpec.IntValue DEMOTION_SERVICE_BLOCK_COST;
    public static final ForgeConfigSpec.IntValue SUSPENSION_REQUISITION_COST;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_REAL_COIN_PROVIDER_OUTSIDE_LOCAL;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_COMMISSIONER_UUID_OUTSIDE_LOCAL;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_DEBUG_DISABLED_OUTSIDE_LOCAL;

    public static final ForgeConfigSpec.BooleanValue IDENTITY_CARDS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ARTIFACT_REGISTRY_ENABLED;
    public static final ForgeConfigSpec.IntValue ARTIFACT_PENDING_HOURS;
    public static final ForgeConfigSpec.ConfigValue<String> ARTIFACT_SERIAL_PREFIX;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> ARTIFACT_REGULATED_ITEMS;
    public static final ForgeConfigSpec.BooleanValue FORGERY_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends Integer>> FORGERY_TIER_WEIGHTS;
    public static final ForgeConfigSpec.IntValue FORGERY_ANVIL_XP_LICENSED;
    public static final ForgeConfigSpec.IntValue FORGERY_ANVIL_XP_UNLICENSED;
    public static final ForgeConfigSpec.BooleanValue FORGERY_EXEMPLAR_REQUIRED;
    public static final ForgeConfigSpec.BooleanValue ARTIFACT_SCAN_AT_GATES;
    public static final ForgeConfigSpec.IntValue IDENTITY_CARD_VALIDITY_DAYS;

    public static final ForgeConfigSpec.BooleanValue ENVELOPE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ENVELOPE_FALLBACK_TO_CHAT;
    public static final ForgeConfigSpec.IntValue ENVELOPE_MAX_BODY_LENGTH;

    public static final ForgeConfigSpec.BooleanValue ARCHIVE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ARCHIVE_COMMISSIONER_ALWAYS;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_FOLDERS_PER_OWNER;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_SHEETS_PER_FOLDER;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_CATALOG_PER_FOLDER;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_TITLE_LENGTH;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_CONTENT_LENGTH;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_RECIPIENTS;
    public static final ForgeConfigSpec.IntValue ARCHIVE_MAX_COPIES_PER_OPERATION;

    public static final ForgeConfigSpec.IntValue ROOM_RETENTION_LIMIT;
    public static final ForgeConfigSpec.IntValue ROOM_MAX_DIMENSION;
    public static final ForgeConfigSpec.IntValue ROOM_MAX_BLOCKS;
    public static final ForgeConfigSpec.IntValue ROOM_WAITLIST_RETENTION_DAYS;
    public static final ForgeConfigSpec.IntValue ROOM_MIN_INTERIOR_X;
    public static final ForgeConfigSpec.IntValue ROOM_MIN_INTERIOR_Y;
    public static final ForgeConfigSpec.IntValue ROOM_MIN_INTERIOR_Z;
    public static final ForgeConfigSpec.BooleanValue ROOM_REQUIRE_SINGLE_DOOR;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> ROOM_ALLOWED_ACCESS_BLOCKS;

    public static final ForgeConfigSpec.BooleanValue FINES_ENABLED;
    public static final ForgeConfigSpec.BooleanValue APPEALS_ENABLED;
    public static final ForgeConfigSpec.IntValue FINE_ONLINE_DAYS_UNTIL_ESCALATION;
    public static final ForgeConfigSpec.IntValue FINE_MINECRAFT_DAY_MINUTES;
    public static final ForgeConfigSpec.IntValue FINE_MAX_LAW_LENGTH;
    public static final ForgeConfigSpec.IntValue FINE_MAX_DESCRIPTION_LENGTH;
    public static final ForgeConfigSpec.BooleanValue FINE_PAYMENT_REQUIRES_RECEPTION;
    public static final ForgeConfigSpec.IntValue APPEAL_DECISION_TIMEOUT_REAL_DAYS;
    public static final ForgeConfigSpec.IntValue APPEAL_MAX_REASON_LENGTH;
    public static final ForgeConfigSpec.IntValue APPEAL_MAX_PER_WINDOW;
    public static final ForgeConfigSpec.IntValue APPEAL_ABUSE_WINDOW_DAYS;
    public static final ForgeConfigSpec.IntValue APPEAL_ABUSE_BLOCK_DAYS;
    public static final ForgeConfigSpec.IntValue FINE_ESCALATION_MISSION_MINUTES;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends Integer>> FINE_ALLOWED_AMOUNTS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SENTENCE_DAYS_BY_AMOUNT;

    public static final ForgeConfigSpec.BooleanValue PRISON_ENABLED;
    public static final ForgeConfigSpec.IntValue PRISON_MAX_CELLS;
    public static final ForgeConfigSpec.IntValue PRISON_ACTIVE_MINUTES_PER_DAY;
    public static final ForgeConfigSpec.IntValue PRISON_DEFAULT_SENTENCE_DAYS;
    public static final ForgeConfigSpec.IntValue PRISON_AFK_GRACE_SECONDS;
    public static final ForgeConfigSpec.IntValue PRISON_MAX_SENTENCE_DAYS;
    public static final ForgeConfigSpec.IntValue PRISON_ARREST_RADIUS;
    public static final ForgeConfigSpec.IntValue PRISON_RETENTION_LIMIT;
    public static final ForgeConfigSpec.IntValue CELL_TAMPER_SECONDS;
    public static final ForgeConfigSpec.IntValue CELL_TAMPER_QUICK_SECONDS;
    public static final ForgeConfigSpec.DoubleValue CELL_TAMPER_RANGE;
    public static final ForgeConfigSpec.IntValue CELL_BROKEN_MINUTES;
    public static final ForgeConfigSpec.DoubleValue MANHUNT_GUARD_DETECT_RADIUS;
    public static final ForgeConfigSpec.IntValue MANHUNT_MINUTES;
    public static final ForgeConfigSpec.IntValue MANHUNT_HINT_SECONDS;
    public static final ForgeConfigSpec.IntValue MANHUNT_HINT_BASE_RADIUS;
    public static final ForgeConfigSpec.DoubleValue MANHUNT_HINT_GROWTH_PER_MINUTE;
    public static final ForgeConfigSpec.IntValue MANHUNT_RECAPTURE_PENALTY_DAYS;
    public static final ForgeConfigSpec.BooleanValue TRANSFER_RIDE_ENABLED;
    public static final ForgeConfigSpec.DoubleValue TRANSFER_MIN_RIDE_BLOCKS;
    public static final ForgeConfigSpec.IntValue TRANSFER_ESCORT_WAIT_MINUTES;
    public static final ForgeConfigSpec.IntValue TRANSFER_MAX_ESCORTS;
    public static final ForgeConfigSpec.DoubleValue TRANSFER_WALK_BLOCKS_PER_HOUR;
    public static final ForgeConfigSpec.DoubleValue TRANSFER_RISK_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue ESCAPE_DIG_CLICKS;
    public static final ForgeConfigSpec.IntValue ESCAPE_DIG_COOLDOWN_MS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> ESCAPE_TUNNEL_BLOCKS;
    public static final ForgeConfigSpec.IntValue CELL_PICK_SECONDS;
    public static final ForgeConfigSpec.IntValue CELL_PICK_JAM_PERCENT;
    public static final ForgeConfigSpec.IntValue CELL_JAMMED_MINUTES;
    public static final ForgeConfigSpec.IntValue CELL_PICK_OPEN_MINUTES;
    public static final ForgeConfigSpec.IntValue BRIBE_POST_PRICE;
    public static final ForgeConfigSpec.DoubleValue BRIBE_RADIUS;
    public static final ForgeConfigSpec.IntValue BRIBE_DOOR_OPEN_SECONDS;
    public static final ForgeConfigSpec.IntValue BRIBE_OFFER_MS;
    public static final ForgeConfigSpec.IntValue BRIBE_NPC_ACCEPT_PERCENT;
    public static final ForgeConfigSpec.IntValue BLEND_GRACE_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> CONTRABAND_ITEMS;
    public static final ForgeConfigSpec.IntValue TUNNEL_FOUND_PENALTY_MINUTES;
    public static final ForgeConfigSpec.DoubleValue INSPECTION_RADIUS;
    public static final ForgeConfigSpec.IntValue ESCAPE_RETENTION_LIMIT;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> JOB_DEFS;
    public static final ForgeConfigSpec.IntValue TRADE_OFFER_MS;
    public static final ForgeConfigSpec.IntValue STANDING_TUNNEL_PENALTY;
    public static final ForgeConfigSpec.IntValue STANDING_JAM_PENALTY;
    public static final ForgeConfigSpec.IntValue INSPECTION_CALL_INTERVAL_MINUTES;
    public static final ForgeConfigSpec.IntValue JOB_RETENTION_LIMIT;
    public static final ForgeConfigSpec.IntValue PAROLE_MIN_STANDING;
    public static final ForgeConfigSpec.IntValue PAROLE_MIN_SERVED_PERCENT;
    public static final ForgeConfigSpec.IntValue PAROLE_CLEAN_HOURS;
    public static final ForgeConfigSpec.IntValue PAROLE_OBJECTION_MINUTES;
    public static final ForgeConfigSpec.IntValue PAROLE_REFUSAL_COOLDOWN_HOURS;
    public static final ForgeConfigSpec.IntValue PAROLE_LENGTH_HOURS;
    public static final ForgeConfigSpec.IntValue PAROLE_CHECK_IN_HOURS;
    public static final ForgeConfigSpec.IntValue PAROLE_BAIL_AMOUNT;
    public static final ForgeConfigSpec.IntValue PAROLE_CONDITIONAL_HOURS;
    public static final ForgeConfigSpec.DoubleValue ESCORT_TETHER_RADIUS;
    public static final ForgeConfigSpec.DoubleValue ESCORT_GATE_BYPASS_RADIUS;
    public static final ForgeConfigSpec.DoubleValue ESCORT_TELEPORT_DISTANCE;
    public static final ForgeConfigSpec.IntValue LOCKER_CHESTS_PER_PRISONER;

    public static final ForgeConfigSpec.BooleanValue AUDIT_ENABLED;
    public static final ForgeConfigSpec.IntValue AUDIT_RETENTION_LIMIT;

    public static final ForgeConfigSpec.BooleanValue COMPLAINTS_ENABLED;
    public static final ForgeConfigSpec.IntValue COMPLAINT_MAX_DESCRIPTION_LENGTH;
    public static final ForgeConfigSpec.IntValue COMPLAINT_MAX_EVIDENCE_LENGTH;
    public static final ForgeConfigSpec.IntValue COMPLAINT_MAX_ACTIVE_PER_COMPLAINANT;
    public static final ForgeConfigSpec.IntValue COMPLAINT_MAX_PARTICIPANTS;
    public static final ForgeConfigSpec.IntValue COMPLAINT_DEFAULT_SEVERITY;
    public static final ForgeConfigSpec.IntValue COMPLAINT_MAX_REWARD;
    public static final ForgeConfigSpec.IntValue COMPLAINT_MAX_REWARD_PER_REVIEWER_PER_DAY;
    public static final ForgeConfigSpec.IntValue COMPLAINT_SLA_DAYS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> COMPLAINT_REWARD_BY_SEVERITY;

    public static final ForgeConfigSpec.BooleanValue DEBUG_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DEBUG_LOCAL_ONLY;
    public static final ForgeConfigSpec.BooleanValue DEBUG_REVEAL_QUIZ_ANSWERS;
    public static final ForgeConfigSpec.BooleanValue DEBUG_ALLOW_GRANT_RANK;
    public static final ForgeConfigSpec.BooleanValue DEBUG_ALLOW_COMMISSIONER_OVERRIDE;
    public static final ForgeConfigSpec.BooleanValue TEST_COMMANDS_ENABLED;

    public static final ForgeConfigSpec.IntValue COMMAND_ADMIN_LEVEL;
    public static final ForgeConfigSpec.IntValue COMMAND_SETUP_LEVEL;
    public static final ForgeConfigSpec.BooleanValue QUIZ_ENABLED;
    public static final ForgeConfigSpec.BooleanValue MANHUNT_ENABLED;
    public static final ForgeConfigSpec.IntValue MANHUNT_RETENTION_LIMIT;
    public static final ForgeConfigSpec.IntValue TRANSFER_RETENTION_LIMIT;
    public static final ForgeConfigSpec.BooleanValue PAROLE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ESCAPE_DISGUISE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ESCAPE_BRIBES_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ESCAPE_LOCK_BREAKING_ENABLED;
    public static final ForgeConfigSpec.BooleanValue ESCAPE_DIGGING_ENABLED;
    public static final ForgeConfigSpec.BooleanValue JOBS_TRADE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue JOBS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DISPATCH_ENABLED;
    public static final ForgeConfigSpec.BooleanValue REPORTS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue AUDIENCES_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DELEGATION_ENABLED;
    public static final ForgeConfigSpec.IntValue DELEGATION_SWEEP_SECONDS;
    public static final ForgeConfigSpec.IntValue DELEGATION_TIMEOUT_HOURS;
    public static final ForgeConfigSpec.BooleanValue ARMY_ENABLED;
    public static final ForgeConfigSpec.IntValue ARMY_AUTO_INTERVAL_MINUTES;
    public static final ForgeConfigSpec.IntValue ARMY_MUSTER_DELAY_MINUTES;
    public static final ForgeConfigSpec.IntValue ARMY_ACTIVE_WINDOW_MINUTES;
    public static final ForgeConfigSpec.DoubleValue WHIP_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue WHIP_KNOCKBACK;
    public static final ForgeConfigSpec.IntValue NESTED_CONTAINER_DEPTH;
    public static final ForgeConfigSpec.DoubleValue DOCUMENT_INSPECT_RADIUS;
    public static final ForgeConfigSpec.DoubleValue WITNESS_RADIUS;
    public static final ForgeConfigSpec.IntValue BOUNTY_MIN_POSTER_RANK;
    public static final ForgeConfigSpec.DoubleValue PATROL_CUFF_RANGE;
    public static final ForgeConfigSpec.DoubleValue PATROL_MELEE_RANGE;
    public static final ForgeConfigSpec.DoubleValue PATROL_MELEE_STOP_HEALTH;
    public static final ForgeConfigSpec.IntValue BOARD_POSTING_DAYS;
    public static final ForgeConfigSpec.DoubleValue BOARD_REACH;
    public static final ForgeConfigSpec.DoubleValue RESUSCITATION_DISTANCE;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> GRADE_NAMES;

    public static final ForgeConfigSpec SPEC;
    /** {@code section.key} of the settings that are read once, when the server starts. */
    static final java.util.Set<String> AFTER_RESTART;
    /** {@code section.key} of the settings that no command changes. */
    static final java.util.Set<String> FILE_ONLY;
    static final java.util.Map<String, SettingsBuilder.Limits> LIMITS;

    static {
        // The file ships in English; toPolicies() shows the shipped names and
        // questions in the configured language and keeps custom ones.
        var defaults = new StrajaPolicies();

        B.sectionComment(
                "Change settings in this file, or in game with /straja config.",
                "Every setting applies at once, unless its comment names a restart.",
                "Item, block and entity lists take ids, #tags, modid:* and *.").push("general");
        LANGUAGE = B.comment(
                        "Language of the text everyone shares: books, letters, records.",
                        "en_us and ro_ro ship with the mod. For another language, or to reword",
                        "messages, add config/straja/lang/<language>.json: it maps the English",
                        "text of a message to your text. Books already written keep their language.")
                .define("language", StrajaLanguage.ENGLISH, StrajaLanguage::isLanguageCode);
        PLAYER_LANGUAGE = B.comment(
                        "Show desks, forms and chat in the language of each player's",
                        "game when Straja has it, and in the language above when it does not.",
                        "false: everyone sees the language above. Item names and short notices",
                        "always follow the player's game.")
                .define("playerLanguage", true);
        B.pop();

        B.push("identity");
        COMMISSIONER_NAME = B.fileOnly("Configured commissioner account name (local fallback only). "
                        + "Prefer /straja setup commissioner; no name ships by default.")
                .define("commissionerName", "");
        COMMISSIONER_UUID = B.fileOnly("Canonical commissioner UUID. Required outside local environments.")
                .define("commissionerUuid", "");
        COMMISSIONER_TITLE = B.comment("Display title for the commissioner in rules/status text.")
                .define("commissionerTitle", defaults.commissionerTitle);
        NATIVE_FACTION_MAX_LENGTH = B.comment(
                        "Maximum length of a player's self-declared native faction name.")
                .defineInRange("nativeFactionMaxLength", defaults.nativeFactionMaxLength, 4, 200);
        REQUIRE_UUID = B.fileOnly(
                        "true: the commissioner is recognised by UUID only, never by name.")
                .define("requireUuid", false);
        ALLOW_NAME_FALLBACK = B.fileOnly(
                        "Lets a commissioner without a set UUID be recognised by account name in the local environment.")
                .define("allowNameFallback", true);
        ENVIRONMENT = B.fileOnly("local, staging or production. Outside local, test and debug commands stay off.").define("environment", "local");
        B.pop();

        B.push("npc");
        NPC_PROVIDER_MODE = B.afterRestart(
                        "customnpcs is the player-facing provider. desk-menu serves canonically bound",
                        "hosts as chest-menu desks. debug-text is a diagnostic mirror only.")
                .define("providerMode", defaults.npcProviderMode,
                        StrajaServerConfig::isNpcProviderMode);
        NPC_DEBUG_TEXT_ENABLED = B.afterRestart(
                        "Explicitly permits the debug-text provider; it never becomes a normal player surface.")
                .define("debugTextEnabled", defaults.npcDebugTextEnabled);
        NPC_SOLDIER_COINS_MIN = B.comment(
                        "Brass coins a fallen officer drops; farming soldiers pays.")
                .defineInRange("soldierCoinsMin", defaults.npcSoldierCoinsMin, 0, 640);
        NPC_SOLDIER_COINS_MAX = B.comment(
                        "Most Brass coins a fallen officer drops.")
                .defineInRange("soldierCoinsMax", defaults.npcSoldierCoinsMax, 0, 640);
        NPC_SOLDIER_XP = B.comment("Experience a fallen officer yields.")
                .defineInRange("soldierXp", defaults.npcSoldierXp, 0, 1000);
        B.pop();

        B.push("npcMenus");
        NPC_MENUS_ENABLED = B.comment(
                        "Renders native-NPC interactions as vanilla chest-menu desks; when off",
                        "(or when the player is virtual/headless) the clickable chat surface stays the fallback.")
                .define("enabled", true);
        NPC_DESK_PROVIDER_ENABLED = B.comment(
                        "Registers the desk-menu surface provider so a canonically bound NPC",
                        "(/straja npc bind-desk or 'provider migrate desk-menu') renders the same",
                        "chest-menu desk; CustomNPCs-owned bindings are never claimed.")
                .define("deskProviderEnabled", true);
        B.pop();

        B.push("outbound");
        DISCORD_WEBHOOK_URL = B.comment(
                        "Optional Discord webhook URL. Leave blank to disable outbound delivery.",
                        "Never expose this value through commands or diagnostics.")
                .define("discordWebhookUrl", "");
        B.pop();

        B.push("identityCards");
        IDENTITY_CARDS_ENABLED = B.comment("Enable the issuing and checking of physical ID cards.")
                .define("enabled", defaults.identityCardsEnabled);
        IDENTITY_CARD_VALIDITY_DAYS = B.comment("Real-time validity period for a new ID card.")
                .defineInRange("validityDays", defaults.identityCardValidityDays, 1, 3650);
        B.pop();

        B.push("artifactRegistry");
        ARTIFACT_REGISTRY_ENABLED = B.comment(
                        "Central registry of serial-marked regulated artifacts plus",
                        "the Inspector/Transporter licensing surfaces.")
                .define("enabled", defaults.artifactRegistryEnabled);
        ARTIFACT_PENDING_HOURS = B.comment(
                        "Real-time maturation window: a freshly registered artifact",
                        "stays PENDING this long before it counts as legal.")
                .defineInRange("pendingMaturationHours", defaults.artifactPendingHours, 0, 8760);
        ARTIFACT_SERIAL_PREFIX = B.comment(
                        "Serial prefix for authentic registry marks (displayed as #<prefix><n>).",
                        "Must not be FRG-; that namespace belongs to forged shadow records.")
                .define("serialPrefix", defaults.artifactSerialPrefix,
                        StrajaServerConfig::isSafeSerialPrefix);
        ARTIFACT_REGULATED_ITEMS = B.comment(
                        "Items (ids, #tags, modid:*, *) that count as regulated weapons and",
                        "have to be registered at checkpoints.")
                .defineListAllowEmpty(List.of("regulatedItemIds"),
                        new java.util.ArrayList<>(defaults.artifactRegulatedItemIds),
                        StrajaServerConfig::isNonBlankString);
        B.pop();

        B.push("forgery");
        FORGERY_ENABLED = B.comment(
                        "Black-market forging engine: unlicensed mark strikes roll",
                        "the quality pyramid and produce visibly defective marks.")
                .define("enabled", defaults.forgeryEnabled);
        FORGERY_TIER_WEIGHTS = B.comment(
                        "Roll weights for forgery tiers N1..N5 (locked pyramid:",
                        "3 near-perfect / 7 fine / 15 passable / 30 rough / 45 crude).",
                        "Non-positive or malformed values fall back to the pyramid.")
                .defineListAllowEmpty(List.of("tierWeights"),
                        new java.util.ArrayList<>(defaults.forgeryTierWeights),
                        o -> o instanceof Integer i && i > 0 && i <= 1000);
        FORGERY_ANVIL_XP_LICENSED = B.comment(
                        "XP levels the anvil charges a licensed inspector per mark strike.")
                .defineInRange("anvilXpLicensed", defaults.forgeryAnvilXpLicensed, 0, 30);
        FORGERY_ANVIL_XP_UNLICENSED = B.comment(
                        "XP levels the anvil charges an unlicensed striker per attempt.")
                .defineInRange("anvilXpUnlicensed", defaults.forgeryAnvilXpUnlicensed, 0, 30);
        FORGERY_EXEMPLAR_REQUIRED = B.comment(
                        "Document forgery requires a genuine registered document in",
                        "the smithing table's template slot; can't fake what's never",
                        "been held. Disable to allow free-form copying.")
                .define("exemplarRequired", defaults.forgeryExemplarRequired);
        B.pop();

        B.push("detection");
        ARTIFACT_SCAN_AT_GATES = B.comment(
                        "Gate scanners validate carried artifact markings: unmarked",
                        "regulated items, malformed marks, and crude forgeries get",
                        "flagged/seized and their holders flagged wanted. Plausible-",
                        "format marks still pass; only trained eyes catch those.")
                .define("artifactScanAtGates", defaults.artifactScanAtGates);
        NESTED_CONTAINER_DEPTH = B.comment(
                        "How deep checkpoints look into containers inside containers. 0: only the inventory itself.")
                .defineInRange("nestedContainerDepth", defaults.nestedContainerDepth, 0, 8);
        DOCUMENT_INSPECT_RADIUS = B.comment(
                        "How close a guard must stand to check the documents of a player, in blocks.")
                .defineInRange("inspectRadiusBlocks", defaults.documentInspectRadius, 1.0, 64.0);
        B.pop();

        B.push("timers");
        CHECKPOINT_UNLOCK_MINUTES = B.comment(
                        "Pause before the next checkpoint opens. The first round of a shift has no pause",
                        "in FREE_BEAT mode, unless an emergency limits the rounds.")
                .defineInRange("checkpointUnlockMinutes", 5, 1, 1440);
        CHECKPOINT_DEADLINE_MINUTES = B.comment(
                        "Minutes a guard has to reach the next checkpoint once it is open.")
                .defineInRange("checkpointDeadlineMinutes", 30, 1, 1440);
        PATROL_MIN_CHECKPOINTS = B.comment(
                        "Minimum placed checkpoints required before a patrol shift can start.")
                .defineInRange("patrolMinCheckpoints", 2, 1, 64);
        PATROL_ROUNDS = B.comment(
                        "Laps of the route that complete a patrol (0 = endless loop).")
                .defineInRange("patrolRounds", 1, 0, 100);
        PATROL_MAX_MINUTES = B.comment(
                        "Hard real-time ceiling for a patrol shift; the shift ends",
                        "gracefully at the cap with accrued salary kept (0 disables).")
                .defineInRange("patrolMaxMinutes", 60, 0, 1440);
        PATROL_MAX_CHECKPOINTS = B.comment(
                        "Upper bound on admin-defined patrol checkpoint slots.")
                .defineInRange("patrolMaxCheckpoints", 16, 1, 128);
        SERVICE_BLOCK_MINUTES = B.comment(
                        "Duty-time interval that earns one service point",
                        "(promotion credit). Salary accrues separately; see [salary].")
                .defineInRange("serviceBlockMinutes", 10, 1, 60);
        FOOD_COOLDOWN_MINUTES = B.comment(
                        "Minutes between two food rations from the Secretary.")
                .defineInRange("foodCooldownMinutes", 30, 1, 1440);
        QUIZ_COOLDOWN_MINUTES = B.comment(
                        "Minutes a player waits after a failed exam before trying again. 0: no wait.")
                .defineInRange("quizCooldownMinutes", 10, 0, 1440);
        RESIGNATION_COOLDOWN_DAYS = B.comment(
                        "Real days a member who resigned waits before applying again. 0: no wait.")
                .defineInRange("resignationCooldownDays", 7, 0, 365);
        RESIGNATION_NOTICE_MINUTES = B.comment(
                        "Minutes of notice between asking to resign and signing it. 0: no notice.")
                .defineInRange("resignationNoticeMinutes", 15, 0, 1440);
        B.pop();

        B.push("mission");
        MISSION_MIN_MINUTES = B.comment(
                        "Shortest time limit a mission may have, in minutes.")
                .defineInRange("minMinutes", 1, 1, 10080);
        MISSION_MAX_MINUTES = B.comment(
                        "Longest time limit a mission may have, in minutes.")
                .defineInRange("maxMinutes", 240, 1, 10080);
        MISSION_MAX_SCHEDULE_DAYS = B.comment(
                        "How many days ahead a mission may be scheduled. 0: only for now.")
                .defineInRange("maxScheduleDays", 7, 0, 365);
        MISSION_MAX_REWARD = B.comment(
                        "Highest coin reward of one mission, in base units (bronze = 1).")
                .defineInRange("maxReward", defaults.missionMaxReward, 0, 1000000);
        MISSION_MAX_XP_REWARD = B.comment(
                        "Highest experience reward of one mission.")
                .defineInRange("maxXpReward", 12, 0, 100000);
        MISSION_MAX_COPIES_PER_DRAFT = B.comment(
                        "How many players one mission draft can be handed to.")
                .defineInRange("maxCopiesPerDraft", 4, 1, 64);
        MISSION_MAX_REWARD_POOL = B.comment(
                        "Highest total reward of all copies of one mission draft, in base units.")
                .defineInRange("maxRewardPool", defaults.missionMaxRewardPool, 0, 1000000);
        MISSION_MAX_REWARD_PER_ISSUER_PER_DAY = B.comment(
                        "Most reward one officer may promise per day, in base units.")
                .defineInRange("maxRewardPerIssuerPerDay",
                defaults.missionMaxRewardPerIssuerPerDay, 0, 1000000);
        MISSION_MAX_ACTIVE_PER_PLAYER = B.comment(
                        "How many missions a player may have open at the same time.")
                .defineInRange("maxActivePerPlayer", 3, 1, 64);
        MISSION_DEFAULT_MIN_RANK = B.comment(
                        "Rank a new mission asks for unless its author changes it (0 = anyone, 4 = Captain).")
                .defineInRange("defaultMinimumRank", 1, 0, 4);
        MISSION_MAX_ASSIGNEES = B.comment(
                        "How many players may work on one shared mission.")
                .defineInRange("maxAssignees", 4, 1, 64);
        MISSION_RETENTION_LIMIT = B.comment(
                        "How many finished missions are kept before the oldest are dropped.")
                .defineInRange("retentionLimit", 200, 1, 10000);
        MISSION_QUICK_CREATE_ENABLED = B.comment("Enables /straja mission create (one-step secretary issue).")
                .define("quickCreateEnabled", true);
        MISSION_QUICK_CREATE_LOCAL_ONLY = B.comment("Restricts quick create to the local environment.")
                .define("quickCreateLocalOnly", true);
        MISSION_REWARD_OVERRIDE_MARGIN = B.comment(
                        "Fraction above the calculated reward that triggers",
                        "the mandatory-reason override gate (0.25 = +25%).")
                .defineInRange("rewardOverrideMargin", defaults.missionRewardOverrideMargin, 0.0, 10.0);
        BOARD_POSTING_DAYS = B.comment(
                        "Real days a mission hangs on the mission board.")
                .defineInRange("boardPostingDays", defaults.missionBoardPostingDays, 1, 365);
        BOARD_REACH = B.comment(
                        "How close a player must stand to the mission board to use it, in blocks.")
                .defineInRange("boardReachBlocks", defaults.missionBoardReach, 1.0, 64.0);
        B.pop();

        B.push("incidents");
        INCIDENTS_ENABLED = B.comment(
                        "Incident reports: players report trouble and guards respond to it.")
                .define("enabled", defaults.incidentsEnabled);
        INCIDENT_CITIZEN_REPORT_COOLDOWN_SECONDS = B.comment(
                        "Seconds a player waits between two incident reports. 0: no wait.")
                .defineInRange(
                "citizenReportCooldownSeconds", defaults.incidentCitizenReportCooldownSeconds, 0, 86400);
        INCIDENT_MAX_ACTIVE_CITIZEN_REPORTS = B.comment(
                        "How many open incident reports one player may have.")
                .defineInRange(
                "maxActiveCitizenReports", defaults.incidentMaxActiveCitizenReports, 1, 100);
        INCIDENT_DEFAULT_EXPIRATION_SECONDS = B.comment(
                        "Seconds until an incident that nobody took closes by itself.")
                .defineInRange(
                "defaultExpirationSeconds", defaults.incidentDefaultExpirationSeconds, 30, 604800);
        INCIDENT_MAX_SUPPORTING_GUARDS = B.comment(
                        "How many guards may join the one who leads an incident.")
                .defineInRange(
                "maxSupportingGuards", defaults.incidentMaxSupportingGuards, 0, 32);
        INCIDENT_MAX_DESCRIPTION_LENGTH = B.comment(
                        "Longest description of an incident, in characters.")
                .defineInRange(
                "maxDescriptionLength", defaults.incidentMaxDescriptionLength, 1, 4000);
        WHISTLE_ENABLED = B.comment(
                        "The alarm whistle calls other guards for help.")
                .define("whistleEnabled", defaults.whistleEnabled);
        WHISTLE_COOLDOWN_SECONDS = B.comment(
                        "Seconds between two blows of the alarm whistle. 0: no wait.")
                .defineInRange(
                "whistleCooldownSeconds", defaults.whistleCooldownSeconds, 0, 86400);
        WHISTLE_SOUND_RADIUS = B.comment(
                        "How far the alarm whistle is heard, in blocks.")
                .defineInRange(
                "whistleSoundRadius", defaults.whistleSoundRadius, 1.0, 256.0);
        B.pop();

        B.push("bolo");
        BOLOS_ENABLED = B.comment(
                        "Wanted notices (BOLO): guards mark players that should be watched or arrested.")
                .define("enabled", defaults.bolosEnabled);
        BOLO_MINIMUM_ISSUER_RANK = B.comment(
                        "Lowest rank that may write a wanted notice (1 = Trainee, 2 = Guard, 3 = Lieutenant, 4 = Captain).")
                .defineInRange(
                "minimumIssuerRank", defaults.boloMinimumIssuerRank, 1, 4);
        BOLO_CANCELLATION_MINIMUM_RANK = B.comment(
                        "Lowest rank that may cancel a wanted notice (1 = Trainee, 2 = Guard, 3 = Lieutenant, 4 = Captain).")
                .defineInRange(
                "cancellationMinimumRank", defaults.boloCancellationMinimumRank, 1, 4);
        BOLO_DEFAULT_EXPIRATION_SECONDS = B.comment(
                        "Seconds until a wanted notice runs out.")
                .defineInRange(
                "defaultExpirationSeconds", defaults.boloDefaultExpirationSeconds, 30, 604800);
        BOLO_MAX_REASON_LENGTH = B.comment(
                        "Longest reason on a wanted notice, in characters.")
                .defineInRange(
                "maxReasonLength", defaults.boloMaxReasonLength, 1, 4000);
        BOLO_MAX_ACTIVE_PER_SUBJECT = B.comment(
                        "How many wanted notices one player may have at the same time.")
                .defineInRange(
                "maxActivePerSubject", defaults.boloMaxActivePerSubject, 1, 100);
        B.pop();

        B.push("evidence");
        EVIDENCE_ENABLED = B.comment(
                        "Guards can seize items as evidence and keep a chain of custody.")
                .define("enabled", defaults.evidenceEnabled);
        SEARCH_RANGE_BLOCKS = B.comment(
                        "How close a guard must stand to a player to search them, in blocks.")
                .defineInRange(
                "searchRangeBlocks", defaults.searchRangeBlocks, 1.0, 32.0);
        EVIDENCE_MAX_REASON_LENGTH = B.comment(
                        "Longest note on a piece of evidence, in characters.")
                .defineInRange(
                "maxReasonLength", defaults.evidenceMaxReasonLength, 1, 4000);
        B.pop();

        B.push("automark");
        AUTO_MARK_KILLS = B.comment(
                        "A player who kills another player unlawfully becomes wanted by itself.")
                .define("kills", defaults.autoMarkKills);
        AUTO_MARK_WITNESS_ONLY = B.comment(
                        "Only mark the killer when a guard or another player was near enough to see it.")
                .define("witnessOnly", defaults.autoMarkWitnessOnly);
        AUTO_BOUNTY_ENABLED = B.comment(
                        "A player who stays wanted long enough gets a bounty by itself.")
                .define("bountyEnabled", defaults.autoBountyEnabled);
        AUTO_BOUNTY_AMOUNT = B.comment(
                        "Size of that automatic bounty, in base units. Kept inside bounty.minAmount and bounty.maxAmount.")
                .defineInRange("bountyAmount", defaults.autoBountyAmount, 0, 1000000);
        AUTO_BOUNTY_AFTER_HOURS = B.comment(
                        "Real hours a player must stay wanted before the automatic bounty is posted.")
                .defineInRange("bountyAfterHours", defaults.autoBountyAfterHours, 0, 720);
        WITNESS_RADIUS = B.comment(
                        "How close somebody must be to a killing to have seen it, in blocks.")
                .defineInRange("witnessRadiusBlocks", defaults.witnessRadius, 1.0, 256.0);
        B.pop();

        B.push("frisk");
        FRISK_ENABLED = B.comment(
                        "Guards can ask a player for a search, and the player can agree or refuse.")
                .define("enabled", defaults.friskEnabled);
        FRISK_RANGE = B.comment(
                        "How close the guard must stand to ask, in blocks.")
                .defineInRange("range", defaults.friskRange, 1.0, 32.0);
        FRISK_OFFER_SECONDS = B.comment(
                        "Seconds the player has to answer.")
                .defineInRange("offerSeconds", defaults.friskOfferSeconds, 5, 300);
        FRISK_COOLDOWN_SECONDS = B.comment(
                        "Seconds before the same player can be asked again.")
                .defineInRange("cooldownSeconds", defaults.friskCooldownSeconds, 0, 600);
        B.pop();

        B.push("patrol");
        PATROL_ENABLED = B.comment(
                        "Patrol officer NPCs chase and arrest wanted players near their post.")
                .define("enabled", defaults.patrolOfficerEnabled);
        PATROL_POST_RADIUS = B.comment(
                        "How far from their post patrol officers may go, in blocks.")
                .defineInRange("postRadius", defaults.patrolPostRadius, 4.0, 128.0);
        PATROL_SCAN_RANGE = B.comment(
                        "How far patrol officers see wanted players, in blocks.")
                .defineInRange("scanRange", defaults.patrolScanRange, 4.0, 128.0);
        PATROL_ENGAGE_COOLDOWN_SECONDS = B.comment(
                        "Seconds between two actions (hit or arrest) of a patrol officer.")
                .defineInRange("engageCooldownSeconds", defaults.patrolEngageCooldownSeconds, 1, 60);
        PATROL_CUFF_RANGE = B.comment(
                        "A patrol officer arrests a wanted player within this many blocks.")
                .defineInRange("cuffRangeBlocks", defaults.patrolCuffRange, 1.0, 8.0);
        PATROL_MELEE_RANGE = B.comment(
                        "A patrol officer hits a wanted player within this many blocks. 0: never hits.")
                .defineInRange("meleeRangeBlocks", defaults.patrolMeleeRange, 0.0, 8.0);
        PATROL_MELEE_STOP_HEALTH = B.comment(
                        "A patrol officer stops hitting at this much health and only arrests. 2.0 = one heart.")
                .defineInRange("meleeStopHealth", defaults.patrolMeleeStopHealth, 0.0, 1024.0);
        B.pop();

        B.push("poster");
        POSTER_ENABLED = B.comment(
                        "Wanted posters: declared spots cycle active bounties on",
                        "display entities, swapping only while nobody watches.")
                .define("enabled", defaults.posterEnabled);
        POSTER_HOLD_RADIUS = B.comment(
                        "A watcher inside this radius freezes the face swap.")
                .defineInRange("holdRadius", defaults.posterHoldRadius, 1.0, 64.0);
        POSTER_CYCLE_SECONDS = B.comment(
                        "Cadence between faces while the spot is unobserved.")
                .defineInRange("cycleSeconds", defaults.posterCycleSeconds, 1, 3600);
        B.pop();

        B.push("mask");
        MASK_ENABLED = B.comment(
                        "A covered face beats casual recognition; patrols must",
                        "close in to see through it. Marks and BOLOs unaffected.")
                .define("enabled", defaults.maskEnabled);
        MASK_RECOGNITION_RADIUS = B.comment(
                        "Inside this distance the engaging officer sees through the mask.")
                .defineInRange("recognitionRadius", defaults.maskRecognitionRadius, 0.5, 32.0);
        MASK_ITEM_IDS = B.comment(
                        "Items that hide the face when worn on the head. Takes ids, #tags, modid:* and *.")
                .defineListAllowEmpty(List.of("itemIds"),
                new java.util.ArrayList<>(defaults.maskItemIds),
                StrajaServerConfig::isNonBlankString);
        B.pop();

        B.push("surrender");
        SURRENDER_ENABLED = B.comment(
                        "A wanted player may turn themselves in; debts settle,",
                        "violent marks book a sentence, no officer required.")
                .define("enabled", defaults.surrenderEnabled);
        SURRENDER_DISCOUNT_PERCENT = B.comment(
                        "Sentence reduction for voluntary surrender; turning",
                        "yourself in is always cheaper than being dragged in.")
                .defineInRange("discountPercent", defaults.surrenderDiscountPercent, 0, 90);
        SURRENDER_OFFER_SECONDS = B.comment(
                        "Cooldown between [Surrender] chat offers to wanted players.")
                .defineInRange("offerSeconds", defaults.surrenderOfferSeconds, 60, 86400);
        B.pop();

        B.push("corruption");
        CORRUPTION_ENABLED = B.comment(
                        "Corrupt guards are accountable: bribe income leaves a",
                        "money trail, reports check it, evidence writes the warrant.")
                .define("enabled", defaults.corruptionEnabled);
        CORRUPTION_REPORT_COOLDOWN = B.comment(
                        "Cooldown between a reporter's corruption accusations.")
                .defineInRange("reportCooldownSeconds", defaults.corruptionReportCooldownSeconds, 0, 86400);
        CORRUPTION_WITNESS_RADIUS = B.comment(
                        "How close a second on-duty guard must stand to witness a bribe.")
                .defineInRange("witnessRadius", defaults.corruptionWitnessRadius, 1.0, 64.0);
        B.pop();

        B.push("cuffs");
        CUFF_REQUEST_TIMEOUT_SECONDS = B.comment(
                        "Seconds a player has to answer a request to be cuffed.")
                .defineInRange("requestTimeoutSeconds", 60, 5, 600);
        SURRENDER_TIMEOUT_SECONDS = B.comment(
                        "Seconds an offered surrender stays open.")
                .defineInRange("surrenderTimeoutSeconds", 15, 1, 300);
        CUFF_SLOWNESS_TICKS = B.comment(
                        "How long the slowness of cuffs lasts each time it is renewed, in ticks (20 = 1 second).")
                .defineInRange("slownessTicks", 40, 1, 1200);
        CUFF_SLOWNESS_AMPLIFIER = B.comment(
                        "Strength of the slowness of cuffs. 0 = Slowness I.")
                .defineInRange("slownessAmplifier", 0, 0, 255);
        CUFF_BREAK_DISTANCE = B.comment(
                        "The cuffs come off when the guard and the cuffed player are further apart than this, in blocks.")
                .defineInRange("breakDistance", 32, 4, 256);
        CUFF_BREAK_GRACE_SECONDS = B.comment(
                        "Seconds they may be that far apart before the cuffs come off.")
                .defineInRange("breakGraceSeconds", 10, 0, 300);
        CUFF_ACTION_LOCK = B.comment(
                        "Cuffed players cannot use items, blocks or attack.")
                .define("actionLock", true);
        HIDE_HELD_ITEM_WHEN_POSSIBLE = B.comment(
                        "Puts the held item of a cuffed player away when there is a free slot.")
                .define("hideHeldItemWhenPossible", true);
        GENERIC_KEY_TOKENS = B.comment(
                        "Items of other mods open cuffs when their id contains one of these words. See custody.universalKeyEnabled.")
                .defineListAllowEmpty(List.of("genericKeyTokens"),
                List.of("key", "keycard", "lockpick"), () -> "", o -> o instanceof String);
        B.pop();

        B.push("restraints");
        ROPE_SLOWNESS_TICKS = B.comment(
                        "How long the slowness of the rope lasts each time it is renewed, in ticks (20 = 1 second).")
                .defineInRange("ropeSlownessTicks", 40, 1, 1200);
        ROPE_SLOWNESS_AMPLIFIER = B.comment(
                        "Strength of the slowness of the rope. 1 = Slowness II.")
                .defineInRange("ropeSlownessAmplifier", 1, 0, 255);
        HEAD_SACK_BLINDNESS_TICKS = B.comment(
                        "How long the blindness of the head sack lasts each time it is renewed, in ticks (20 = 1 second).")
                .defineInRange("headSackBlindnessTicks", 40, 1, 1200);
        RESTRAINT_ACTION_LOCK = B.comment(
                        "Tied players cannot use items, blocks or attack.")
                .define("actionLock", true);
        B.pop();

        B.push("downed");
        DOWNED_ENABLED = B.comment("A lethal hit knocks a player out instead of killing them at once.")
                .define("enabled", true);
        DOWNED_ONLY_FROM_PEOPLE = B.comment(
                        "Only hits by players and Straja NPCs knock players out. Falls, mobs, lava and",
                        "other causes kill as usual. Set to false to knock players out on any lethal hit.",
                        "/kill and the void always kill.")
                .define("onlyFromPeople", defaults.downedOnlyFromPeople);
        DOWNED_COOLDOWN_SECONDS = B.comment(
                        "Seconds a knocked out player lies on the ground before waking up.")
                .defineInRange("cooldownSeconds", 60, 1, 3600);
        DOWNED_SLOWNESS_TICKS = B.comment(
                        "How long the slowness of a knocked out player lasts each time it is renewed, in ticks (20 = 1 second).")
                .defineInRange("slownessTicks", 40, 1, 1200);
        DOWNED_SLOWNESS_AMPLIFIER = B.comment(
                        "Strength of the slowness of a knocked out player. 255 = cannot move.")
                .defineInRange("slownessAmplifier", 255, 0, 255);
        DOWNED_WAKE_HEALTH_RATIO = B.comment(
                        "Part of their full health a player wakes up with (0.5 = half).")
                .defineInRange("wakeHealthRatio", 0.5, 0.0, 1.0);
        DOWNED_FREEZE_IN_PLACE = B.comment(
                        "Knocked out players stay where they fell.")
                .define("freezeInPlace", true);
        DOWNED_ACTION_LOCK = B.comment(
                        "Knocked out players cannot use items, blocks or attack.")
                .define("actionLock", true);
        B.pop();

        B.push("custody");
        CARRY_TRANSPORT_DEADLINE_SECONDS = B.comment(
                        "Maximum time a carried player may remain in transport without delivery.")
                .defineInRange("carryTransportDeadlineSeconds", defaults.carryTransportDeadlineSeconds, 1, 86400);
        RESUSCITATION_TIMEOUT_SECONDS = B.comment(
                        "Seconds until an unfinished attempt to revive a player lapses.")
                .defineInRange(
                "resuscitationTimeoutSeconds", defaults.resuscitationTimeoutSeconds, 1, 3600);
        RESUSCITATION_PROGRESS_PERCENT = B.comment(
                        "Progress needed to revive a knocked out player, in percent.")
                .defineInRange(
                "resuscitationProgressPercent", defaults.resuscitationProgressPercent, 1, 100);
        UNCONSCIOUS_CUSTODY_DURATION_SECONDS = B.comment(
                        "Seconds a prisoner delivered unconscious stays unconscious.")
                .defineInRange(
                "unconsciousCustodyDurationSeconds", defaults.unconsciousCustodyDurationSeconds, 1, 86400);
        JAIL_DELIVERY_DEADLINE_SECONDS = B.comment(
                        "Seconds guards have to bring an arrested player to the jail.")
                .defineInRange(
                "jailDeliveryDeadlineSeconds", defaults.jailDeliveryDeadlineSeconds, 1, 86400);
        JAIL_AUTOMATIC_REVIVAL_ENABLED = B.comment(
                        "Unconscious prisoners wake up by themselves in jail.")
                .define(
                "jailAutomaticRevivalEnabled", defaults.jailAutomaticRevivalEnabled);
        JAIL_AUTOMATIC_REVIVAL_DELAY_SECONDS = B.comment(
                        "Seconds until they wake up.")
                .defineInRange(
                "jailAutomaticRevivalDelaySeconds", defaults.jailAutomaticRevivalDelaySeconds, 1, 86400);
        SECOND_WEAPON_HIT_BEHAVIOR = B.comment(
                        "What a second weapon hit does to a knocked out player nobody has tied up.",
                        "CANCEL: they survive it. Every other value: they die.")
                .define("secondWeaponHitBehavior", defaults.secondWeaponHitBehavior,
                StrajaServerConfig::isDamageBehavior);
        ORDINARY_DAMAGE_BEHAVIOR = B.comment(
                        "What a lethal hit does.",
                        "ALLOW: knocks the player out when [downed] allows it, and does nothing to a player already down.",
                        "KILL: always kills. CANCEL: the hit does nothing.")
                .define("ordinaryDamageBehavior", defaults.ordinaryDamageBehavior,
                StrajaServerConfig::isDamageBehavior);
        NON_WEAPON_DAMAGE_BEHAVIOR = B.comment(
                        "The same for lethal damage without a weapon (ALLOW, KILL or CANCEL).")
                .define("nonWeaponDamageBehavior", defaults.nonWeaponDamageBehavior,
                StrajaServerConfig::isDamageBehavior);
        EXCEPTIONAL_DAMAGE_BEHAVIOR = B.comment(
                        "What /kill, the void and executions do.",
                        "CANCEL: nothing to a player in custody. Every other value: they kill.")
                .define("exceptionalDamageBehavior", defaults.exceptionalDamageBehavior,
                StrajaServerConfig::isDamageBehavior);
        CRIMINAL_ROPE_ENABLED = B.comment(
                        "Anyone can tie up knocked out players with a rope.")
                .define("criminalRopeEnabled", defaults.criminalRopeEnabled);
        CRIMINAL_CUTTER_ENABLED = B.comment(
                        "Bolt cutters and crowbars cut the rope off a tied player.")
                .define("criminalCutterEnabled", defaults.criminalCutterEnabled);
        POLICE_CUFFS_ENABLED = B.comment(
                        "Guards can use cuffs.")
                .define("policeCuffsEnabled", defaults.policeCuffsEnabled);
        UNIVERSAL_KEY_ENABLED = B.comment(
                        "Keys of other mods open cuffs. cuffs.genericKeyTokens says which items count.")
                .define("universalKeyEnabled", defaults.universalKeyEnabled);
        BLACK_SACK_APPLICATION_ENABLED = B.comment(
                        "Players can pull a sack over the head of a tied player.")
                .define(
                "blackSackApplicationEnabled", defaults.blackSackApplicationEnabled);
        BLACK_SACK_REMOVAL_ENABLED = B.comment(
                        "Players can take the sack off another player.")
                .define(
                "blackSackRemovalEnabled", defaults.blackSackRemovalEnabled);
        BLACK_SACK_SELF_REMOVAL = B.comment(
                        "Players can take the sack off their own head once their hands are free.")
                .define("blackSackSelfRemoval", defaults.blackSackSelfRemoval);
        RESUSCITATION_DISTANCE = B.comment(
                        "How close a player must stay to the one they revive, in blocks.")
                .defineInRange("resuscitationDistanceBlocks", defaults.resuscitationDistance, 1.0, 32.0);
        B.pop();

        B.push("recovery");
        LOGOUT_RECOVERY_BEHAVIOR = B.comment(
                        "What happens to cuffs, rope and knock-out when a player logs out.",
                        "RETAIN: nothing changes. CLEAR_ALL: all of it ends. RELEASE_RESTRAINTS: cuffs and rope come off.",
                        "RELEASE_TRANSPORT: only carrying ends. WAKE: the player wakes up.")
                .define("logout", defaults.logoutRecoveryBehavior,
                StrajaServerConfig::isRecoveryBehavior);
        RESTART_RECOVERY_BEHAVIOR = B.comment(
                        "The same for a server restart: RETAIN, CLEAR_ALL, RELEASE_RESTRAINTS, RELEASE_TRANSPORT or WAKE.")
                .define("restart", defaults.restartRecoveryBehavior,
                StrajaServerConfig::isRecoveryBehavior);
        DEATH_RECOVERY_BEHAVIOR = B.comment(
                        "The same for a player who dies: RETAIN, CLEAR_ALL, RELEASE_RESTRAINTS, RELEASE_TRANSPORT or WAKE.")
                .define("death", defaults.deathRecoveryBehavior,
                StrajaServerConfig::isRecoveryBehavior);
        DIMENSION_CHANGE_RECOVERY_BEHAVIOR = B.comment(
                        "The same for a player who changes dimension: RETAIN, CLEAR_ALL, RELEASE_RESTRAINTS, RELEASE_TRANSPORT or WAKE.")
                .define(
                "dimensionChange", defaults.dimensionChangeRecoveryBehavior,
                StrajaServerConfig::isRecoveryBehavior);
        MISSING_DESTINATION_RECOVERY_BEHAVIOR = B.comment(
                        "The same when the place a prisoner should go to is gone: RETAIN, CLEAR_ALL, RELEASE_RESTRAINTS, RELEASE_TRANSPORT or WAKE.")
                .define(
                "missingDestination", defaults.missingDestinationRecoveryBehavior,
                StrajaServerConfig::isRecoveryBehavior);
        B.pop();

        B.push("arrestRewards");
        ARREST_REWARD_MIN = B.comment(
                        "Lowest reward for an arrest, in base units (bronze = 1).")
                .defineInRange("minimum", 25, 0, 1000000);
        ARREST_REWARD_MAX = B.comment(
                        "Highest reward for an arrest, in base units.")
                .defineInRange("maximum", 1000, 0, 1000000);
        ARREST_REWARD_MAX_DAILY = B.comment(
                        "Most arrest rewards one guard can earn per day, in base units.")
                .defineInRange("maxDailyPayout", 1000, 0, 1000000);
        ARREST_MINOR_DIVIDER = B.comment(
                        "The reward for a minor offence is divided by this.")
                .defineInRange("minorDivider", 5, 1, 100);
        ARREST_ALIVE_MULTIPLIER = B.comment(
                        "The reward is multiplied by this when the suspect was brought in alive.")
                .defineInRange("aliveMultiplier", 4, 1, 100);
        ARREST_DEATH_MULTIPLIER = B.comment(
                        "The reward is multiplied by this when the suspect died. 0: no reward.")
                .defineInRange("deathMultiplier", 1, 0, 100);
        B.pop();

        B.push("economy");
        COIN_BRONZE_ITEM = B.comment(
                        "Item IDs for the four coin denominations (values 1, 64, 4096, 262144).",
                        "Any mod's items work. An ID that no installed mod provides falls",
                        "back to Straja's own coin.")
                .define("bronzeCoin", "straja:bronze_coin", StrajaServerConfig::isItemId);
        COIN_BRASS_ITEM = B.comment(
                        "Item id of the second coin.")
                .define("brassCoin", "straja:brass_coin", StrajaServerConfig::isItemId);
        COIN_SILVER_ITEM = B.comment(
                        "Item id of the third coin.")
                .define("silverCoin", "straja:silver_coin", StrajaServerConfig::isItemId);
        COIN_GOLD_ITEM = B.comment(
                        "Item id of the fourth coin.")
                .define("goldCoin", "straja:gold_coin", StrajaServerConfig::isItemId);
        COIN_TIER_RATIO = B.comment(
                        "Value multiplier between consecutive coin tiers (default 64;",
                        "bronze=1, brass=64, silver=4096, gold=262144).")
                .defineInRange("tierRatio", 64, 2, 256);
        COIN_BRASS_VALUE = B.comment(
                        "Explicit base-unit values per tier; 0 = derive from tierRatio.")
                .defineInRange("brassValue", 0, 0, Integer.MAX_VALUE);
        COIN_SILVER_VALUE = B.comment(
                        "Value of the third coin in base units; 0 = worked out from tierRatio.")
                .defineInRange("silverValue", 0, 0, Integer.MAX_VALUE);
        COIN_GOLD_VALUE = B.comment(
                        "Value of the fourth coin in base units; 0 = worked out from tierRatio.")
                .defineInRange("goldValue", 0, 0, Integer.MAX_VALUE);
        B.pop();

        B.push("labor_camp");
        LABOR_FREEDOM_MODE = B.comment(
                        "How penal freedom prices compute: \"flat\" (fixed base-coin price)",
                        "or \"fines_multiplier\" (outstanding fines x multiplier).",
                        "Used for new camps; /straja prison camp set-freedom-price changes one camp.")
                .define("freedomPriceMode", "flat", StrajaServerConfig::isFreedomPriceMode);
        LABOR_FREEDOM_FLAT_PRICE = B.comment(
                        "Default flat buyout price in base units (bronze = 1).",
                        "Default 4096 = one Silver Coin.")
                .defineInRange("freedomFlatPrice", 4096, 0, Integer.MAX_VALUE);
        LABOR_FREEDOM_FINE_MULTIPLIER = B.comment(
                        "Multiplier over outstanding fines when freedomPriceMode is fines_multiplier.")
                .defineInRange("freedomFineMultiplier", 2.0, 0.0, 1000.0);
        B.pop();

        B.push("bounty");
        BOUNTY_ENABLED = B.comment(
                        "State-issued player bounties: officer (Lieutenant and up) posts a",
                        "wanted player; any player may capture them with the criminal",
                        "restraint tools (rope, head sack) and deliver them to a",
                        "checkpoint for a full arrest and a state-paid reward.")
                .define("enabled", true);
        BOUNTY_MIN_AMOUNT = B.comment(
                        "Minimum bounty in base units (bronze = 1).")
                .defineInRange("minAmount", 64, 1, Integer.MAX_VALUE);
        BOUNTY_MAX_AMOUNT = B.comment(
                        "Maximum bounty in base units.")
                .defineInRange("maxAmount", 65536, 1, Integer.MAX_VALUE);
        BOUNTY_FINE_MULTIPLIER = B.comment(
                        "Bail fine multiplier over the posted bounty. The state pays",
                        "the hunter the bounty; the captured prisoner owes this",
                        "multiple as a physical-coin bail (or goes to the mines).",
                        "Default 2.0: state pays 1x, recovers 2x.")
                .defineInRange("fineMultiplier", 2.0, 0.0, 1000.0);
        BOUNTY_TTL_DAYS = B.comment(
                        "Real days a bounty stays ACTIVE before expiring unpaid.")
                .defineInRange("ttlDays", 7, 1, 365);
        BOUNTY_SURRENDER_RADIUS = B.comment(
                        "Radius (blocks) inside which a bountied player's",
                        "/straja surrender finds a valid captor.")
                .defineInRange("surrenderRadius", 8.0, 1.0, 64.0);
        BOUNTY_SURRENDER_SECONDS = B.comment(
                        "Seconds a surrender flag stays valid before lapsing.")
                .defineInRange("surrenderFlagSeconds", 120, 5, 3600);
        BOUNTY_TETHER_RADIUS = B.comment(
                        "Leash radius for a civilian bounty escort (blocks).")
                .defineInRange("hunterTetherRadius", 4.5, 1.0, 64.0);
        BOUNTY_TELEPORT_DISTANCE = B.comment(
                        "Snap-back distance for a civilian bounty escort (blocks).")
                .defineInRange("hunterTeleportDistance", 14.0, 4.0, 128.0);
        BOUNTY_BREAK_GRACE_SECONDS = B.comment(
                        "Seconds out of tether range before a civilian escort rope",
                        "breaks and the captive goes free.")
                .defineInRange("hunterBreakGraceSeconds", 20, 1, 3600);
        BOUNTY_BAIL_WINDOW_HOURS = B.comment(
                        "Real hours the captured prisoner's bail stays payable",
                        "before an automatic labor-camp transfer is attempted.")
                .defineInRange("bailWindowHours", 24, 1, 720);
        BOUNTY_DEFAULT_CAMP = B.comment(
                        "Labor camp id for post-bail-window transfers.",
                        "Empty picks the first registered camp; if none exists",
                        "the prisoner keeps cell custody.")
                .define("defaultCampId", "");
        BOUNTY_MIN_POSTER_RANK = B.comment(
                        "Lowest rank that may post or cancel a bounty (1 = Trainee, 2 = Guard, 3 = Lieutenant, 4 = Captain, 5 = Colonel).")
                .defineInRange("minPosterRank", defaults.bountyMinPosterRank, 1, 5);
        B.pop();

        B.push("debt");
        DEBT_ENABLED = B.comment(
                        "Prisoner debt enforcement: a prisoner owing payable",
                        "fines cannot hold coins; a levy sweeps live inventory,",
                        "personal locker chests and pending-locker reservations",
                        "oldest-first; and cannot leave custody while the balance",
                        "exceeds releaseBlockThreshold.")
                .define("enabled", true);
        DEBT_RELEASE_BLOCK_THRESHOLD = B.comment(
                        "Outstanding debt above this many base units blocks release.",
                        "0 = any unpaid debt blocks.")
                .defineInRange("releaseBlockThreshold", 0, 0, Integer.MAX_VALUE);
        DEBT_ON_BLOCKED = B.comment(
                        "Where a debt-blocked release goes: \"CAMP\" transfers the",
                        "debtor to the default labor camp (bounty.defaultCampId,",
                        "else the first registered camp); \"CELL\" refuses the",
                        "release and keeps cell custody.")
                .define("onBlocked", "CAMP", StrajaServerConfig::isDebtOnBlocked);
        B.pop();

        B.push("protocol");
        PROTOCOL_ENABLED = B.comment(
                        "Guided tester protocol (/straja protocol): a written-book",
                        "walkthrough of every mod surface with a spawned mock suspect.",
                        "Operators (or the singleplayer host with cheats on) and",
                        "commissioners can always run it; this flag additionally",
                        "opens it to non-op testers on a dedicated server.")
                .define("enabled", false);
        PROTOCOL_ACTOR_NAME = B.comment(
                        "Display name of the fake suspect the protocol spawns.")
                .define("actorName", defaults.protocolActorName);
        B.pop();

        B.push("inspection");
        INSPECTION_LEDGER_LIMIT = B.comment(
                        "Maximum retained crossing-ledger entries (oldest trimmed).",
                        "Snapshots are heavy; the prototype capped at 2000.",
                        "0 keeps everything (not recommended on busy gates).")
                .defineInRange("ledgerRetentionLimit", 20000, 0, 1_000_000);
        B.pop();

        B.push("storage");
        STORAGE_WATCHED_ITEMS = B.comment(
                        "Items (ids, #tags, modid:*, *) the storage watch tracks, valued in",
                        "units: \"item=units\". Breaking, picking up, or draining",
                        "these inside the picked zone flags the actor as a thief;",
                        "placing them back repays. Defaults mirror the legacy gold",
                        "table; an exact id wins over a tag.")
                .defineListAllowEmpty(List.of("watchedItems"),
                        StrajaPolicies.formatStringIntMap(defaults.storageWatchedItemUnits),
                        StrajaServerConfig::isStringIntEntry);
        STORAGE_ALLIED_TEAMS = B.comment(
                        "Scoreboard teams whose members may handle watched goods",
                        "without being flagged (merchants, vault keepers).")
                .defineListAllowEmpty(List.of("alliedTeams"),
                        new java.util.ArrayList<>(defaults.storageAlliedTeams),
                        StrajaServerConfig::isNonBlankString);
        STORAGE_EXEMPT_PLAYERS = B.comment(
                        "Player names or UUIDs never flagged by the storage watch.")
                .defineListAllowEmpty(List.of("exemptPlayers"),
                        List.of(), StrajaServerConfig::isNonBlankString);
        STORAGE_ALLIES_HANDLE_GOODS = B.comment(
                        "When true, an allied player nearer the chest than any",
                        "outsider vetoes theft attribution for a watched-chest drain.")
                .define("alliesHandleGoods", true);
        STORAGE_HUNT_TEAM = B.comment(
                        "Scoreboard team that receives the hunt quest when a",
                        "thief is flagged.")
                .define("huntTeam", "Straja");
        STORAGE_HUNT_QUEST_ID = B.comment(
                        "Number of the CustomNPCs quest that guards get while a thief is on the run.",
                        "Only used with CustomNPCs. A number without a quest does nothing.")
                .defineInRange("huntQuestId", 2035, 0, 1000000);
        STORAGE_FACTION_ID = B.comment(
                        "Number of the CustomNPCs faction your guard NPCs belong to. Thieves lose their standing with it.",
                        "Only used with CustomNPCs.")
                .defineInRange("factionId", 12, 0, 1000);
        STORAGE_AGGRO_PERIOD_TICKS = B.comment(
                        "How often guard NPCs look for thieves, in ticks (20 = 1 second).")
                .defineInRange("aggroPeriodTicks", 20, 1, 1200);
        STORAGE_CHEST_POLL_TICKS = B.comment(
                        "How often the watched chests are counted, in ticks (20 = 1 second).")
                .defineInRange("chestPollTicks", 10, 1, 1200);
        STORAGE_ENFORCE_PERIOD_TICKS = B.comment(
                        "How often the lost standing of thieves is applied again, in ticks (20 = 1 second).")
                .defineInRange("enforcePeriodTicks", 200, 1, 20000);
        STORAGE_SUSPECT_RANGE = B.comment(
                        "The nearest player within this many blocks of an emptied chest is the suspect.")
                .defineInRange("suspectRange", 8, 1, 128);
        STORAGE_AGGRO_RANGE = B.comment(
                        "Guard NPCs attack thieves within this many blocks.")
                .defineInRange("aggroRange", 16, 1, 256);
        STORAGE_UNARMED_GUARDS_PASSIVE = B.comment(
                        "Faction NPCs holding no weapon never fight: the",
                        "aggro sweep ignores them and retaliation is vetoed.")
                .define("unarmedGuardsPassive", true);
        B.pop();

        B.push("salary");
        SALARY_PER_HOUR = B.comment(
                        "Hourly wage in Bronze coins, per legacy rank level:",
                        "Trainee 64 (1 Brass), Guard 128 (2), Lieutenant 512 (8),",
                        "Captain 1024 (16), Colonel 2048 (32) by default; the",
                        "announced rates at 64 Bronze = 1 Brass.",
                        "Accrues continuously in granularitySeconds chunks.",
                        "Entries: \"rank=coinsPerHour\".")
                .defineListAllowEmpty(List.of("perHour"),
                        StrajaPolicies.formatIntMap(defaults.salaryPerHour),
                        StrajaServerConfig::isIntMapEntry);
        SALARY_PER_GRADE = B.comment(
                        "Hourly wage in Bronze per V2 career grade; the",
                        "announced rates: part-time 1/2/4 Brass (64/128/256",
                        "Bronze), officers 8/16/24/32 Brass (512–2048 Bronze).",
                        "Unmapped grades fall back to the perHour map at their",
                        "legacy projection.",
                        "Entries: \"CAREER_GRADE=coinsPerHour\".")
                .defineListAllowEmpty(List.of("perGrade"),
                        StrajaPolicies.formatStringIntMap(defaults.salaryPerGrade),
                        StrajaServerConfig::isStringIntEntry);
        SALARY_COMMISSIONER_PER_HOUR = B.comment(
                        "Commissioner hourly wage in Bronze (default 2560 = 40 Brass,",
                        "above the announced Colonel rate).")
                .defineInRange("commissionerPerHour", 2560, 0, 100000);
        SALARY_GRANULARITY_SECONDS = B.comment(
                        "Accrual chunk size in seconds; sub-chunk duty time and",
                        "sub-coin fractions carry forward; nothing is truncated.")
                .defineInRange("granularitySeconds", 60, 1, 3600);
        SALARY_MAX_PAID_MINUTES_PER_DAY = B.comment(
                        "Most minutes on duty that are paid per window (see windowMinutes).")
                .defineInRange("maxPaidMinutesPerDay", 240, 0, 100000);
        SALARY_WINDOW_MINUTES = B.comment(
                        "Length of that window in minutes. 1440 = one day.")
                .defineInRange("windowMinutes", 1440, 1, 100000);
        SALARY_ACTIVITY_GRACE_SECONDS = B.comment(
                        "Anti-AFK window in seconds: the wage pauses after this",
                        "long without movement. RP-friendly default; standing",
                        "and talking is presence; chat also counts as activity.")
                .defineInRange("activityGraceSeconds", 900, 5, 86400);
        SALARY_ACTIVITY_MOVE_THRESHOLD = B.comment(
                        "How far a guard must move to count as active, in blocks.")
                .defineInRange("activityMoveThreshold", 0.15, 0.0, 10.0);
        DUTY_AUTO_END_OFFLINE_MINUTES = B.comment(
                        "A disconnect pauses the shift (wage already stops via",
                        "the activity gate); offline longer than this ends it",
                        "on next login; earned wages stay claimable. 0 disables.")
                .defineInRange("dutyAutoEndOfflineMinutes", 5, 0, 1440);
        B.pop();

        B.push("v2Settlements");
        WEEKLY_STIPEND_ENABLED = B.comment(
                        "Pays members a fixed amount every week. Needs weeklyStipendAmount above 0.")
                .define("weeklyStipendEnabled", true);
        WEEKLY_STIPEND_AMOUNT = B.comment(
                        "The weekly amount in base units (bronze = 1). 0: nothing is paid.")
                .defineInRange("weeklyStipendAmount", 0, 0, 1000000);
        WEEKLY_STIPEND_REQUIRED_SERVICE_BLOCKS = B.comment(
                        "Service points a member needs to get the weekly amount.")
                .defineInRange("weeklyStipendRequiredServiceBlocks", 0, 0, 1000000);
        WEEKLY_INACTIVITY_DAYS = B.comment(
                        "Announced weekly minimum: days of silence before a",
                        "member's dossier flags INACTIVE (0 disables).",
                        "A declared absence notice covers the window.")
                .defineInRange("weeklyInactivityDays", 7, 0, 365);
        ABSENCE_MAX_NOTICE_DAYS = B.comment(
                        "Longest absence a member can announce, in real days.")
                .defineInRange("absenceMaxNoticeDays", 30, 1, 365);
        MOBILIZATION_PAY = B.comment(
                        "Pay for answering a mobilization, in base units. 0: none.")
                .defineInRange("mobilizationPay", 0, 0, 1000000);
        B.pop();

        B.push("ranks");
        RANK_NAMES = B.comment(
                        "Display names per rank level (1=Trainee ... 5=Colonel).",
                        "Entries: \"rank=name\". The Commissioner title is a separate",
                        "personnel flag, not a ladder step.")
                .defineListAllowEmpty(List.of("names"),
                        StrajaPolicies.formatIntStringMap(defaults.rankNames),
                        StrajaServerConfig::isIntStringMapEntry);
        TRADE_RANK_NAMES = B.comment(
                        "Display names per trades path level",
                        "(1=Day Laborer, a freelance day hand, 2=Tradesman, a contracted",
                        "one, 3=Master). Entries: \"level=name\".")
                .defineListAllowEmpty(List.of("meseriasNames"),
                        StrajaPolicies.formatIntStringMap(defaults.tradeRankNames),
                        () -> "1=Day Laborer", StrajaServerConfig::isIntStringMapEntry);
        GRADE_NAMES = B.comment(
                        "Names of the grades that have no level of their own.",
                        "Entries: \"GRADE=name\". A grade named here ignores names and meseriasNames.")
                .defineListAllowEmpty(List.of("gradeNames"),
                        StrajaPolicies.formatStringMap(defaults.gradeNames),
                        () -> "OFFICER_MAJOR=Major", StrajaServerConfig::isGradeNameEntry);
        RANK_PREFIX_CHAT = B.comment(
                        "Show the [Rank] prefix on chat messages.")
                .define("prefixChat", defaults.rankPrefixChat);
        RANK_PREFIX_TAB = B.comment(
                        "Show the [Rank] prefix in the TAB player list.")
                .define("prefixTab", defaults.rankPrefixTab);
        RANK_PREFIX_NAMEPLATE = B.comment(
                        "Show the [Rank] prefix on the above-head nameplate.",
                        "Overrides team styling on the plate while enabled.")
                .define("prefixNameplate", defaults.rankPrefixNameplate);
        COMMISSIONER_PREFIX = B.comment(
                        "Display title for the commissioner prefix.")
                .define("comisarTitle", defaults.commissionerPrefix);
        B.pop();

        B.push("reports");
        REPORTS_ENABLED = B.comment(
                        "Members write activity reports.",
                        "false: nobody has to, and none are written for them.")
                .define("enabled", defaults.reportsEnabled);
        REPORT_INTERVAL_DAYS = B.comment(
                        "Days between a member's activity reports.")
                .defineInRange("intervalDays", defaults.reportIntervalDays, 1, 365);
        REPORT_BLOCK_DUTY_WHEN_OVERDUE = B.comment(
                        "Refuse duty start at the Secretary while the member's",
                        "activity report is overdue.")
                .define("blockDutyWhenOverdue", defaults.reportBlockDutyWhenOverdue);
        REPORT_AUTO_FILE_OVERDUE = B.comment(
                        "File a ledger-drafted AUTO_FILED report when a member's",
                        "reporting deadline passes unsigned.")
                .define("autoFileOverdue", defaults.reportsAutoFileOverdue);
        B.pop();

        B.push("audiences");
        AUDIENCES_ENABLED = B.comment(
                        "Members can ask the commissioner for an audience.")
                .define("enabled", defaults.audiencesEnabled);
        AUDIENCE_NOTIFY_COOLDOWN = B.comment(
                        "Minimum seconds between Commissioner notifications for new",
                        "audience requests; notifications are coalesced.")
                .defineInRange("notifyCooldownSeconds", defaults.audienceNotifyCooldownSeconds, 0, 3600);
        B.pop();

        B.push("promotion");
        PROMOTION_SERVICE_BLOCKS = B.comment(
                        "Service blocks required for automatic promotion.",
                        "Entries: \"targetRank=blocks\".")
                .defineListAllowEmpty(List.of("serviceBlocks"),
                        StrajaPolicies.formatIntMap(defaults.promotionServiceBlocks),
                        StrajaServerConfig::isIntMapEntry);
        B.pop();

        B.push("duty");
        FREE_DUTY_MIN_RANK = B.comment(
                        "Guards at or above this rank (and the commissioner) start and",
                        "end shifts at will; no patrol route or checkpoints required.")
                .defineInRange("freeDutyMinRank", defaults.freeDutyMinRank, 1,
                        com.dwurdy.straja.domain.model.Rank.COLONEL.level());
        SECRETARY_RADIUS_BLOCKS = B.comment(
                        "Normal (patrol) duty may only be started or stopped within this",
                        "many blocks of the configured secretary location.")
                .defineInRange("secretaryRadiusBlocks", defaults.secretaryRadiusBlocks, 0, 128);
        CAPTURE_DUTY_FACTION = B.comment(
                        "Capture the guard's scoreboard team at duty start, move them to",
                        "the operational Straja team, and restore the captured team at",
                        "shift end.")
                .define("captureDutyFaction", defaults.captureDutyFaction);
        STRAJA_TEAM_NAME = B.comment(
                        "Scoreboard team applied to on-duty guards.")
                .define("strajaTeamName", defaults.strajaTeamName);
        DUTY_ROUTE_MODE = B.comment(
                        "ROUTE keeps the legacy checkpoint-deadline shift: missing",
                        "a checkpoint window ends duty. FREE_BEAT (default) keeps the",
                        "route as guidance only; a missed beat is a reminder, never",
                        "a termination. Presence plus response work earns the wage.")
                .define("routeMode", defaults.dutyRouteMode);
        DUTY_CHECKPOINT_GUIDE = B.comment(
                        "Show guards on patrol the direction and distance to their next",
                        "checkpoint above the hotbar.")
                .define("checkpointGuide", defaults.dutyCheckpointGuide);
        DUTY_RESPONSE_MULTIPLIER = B.comment(
                        "Wage multiplier while a response credit is active.",
                        "Accepting or joining another member's incident grants",
                        "responseCreditMinutes minutes of multiplied pay.")
                .defineInRange("responseMultiplier", defaults.dutyResponseMultiplier, 1.0, 10.0);
        DUTY_RESPONSE_CREDIT_MINUTES = B.comment(
                        "Minutes of multiplied pay for answering somebody else's incident.")
                .defineInRange("responseCreditMinutes",
                defaults.dutyResponseCreditMinutes, 1, 240);
        B.pop();

        B.push("dispatch");
        DISPATCH_ENABLED = B.comment(
                        "Crimes, bounties and escapes call guards on duty through the dispatch board.",
                        "false: no calls. Reports, wanted notices and bounties still work.")
                .define("enabled", defaults.dispatchEnabled);
        DISPATCH_PUSH_MIN_SEVERITY = B.comment(
                        "Calls at or above this severity push to on-duty members:",
                        "URGENT (default) or ROUTINE. Below the threshold calls",
                        "queue on the dispatch board instead of pushing.")
                .define("pushMinSeverity", defaults.dispatchPushMinSeverity);
        DISPATCH_CALL_TTL_MINUTES = B.comment(
                        "Minutes a call stays answerable at each rank band before",
                        "it widens; an ALL-band expiry retires the call unanswered.")
                .defineInRange("callTtlMinutes", defaults.dispatchCallTtlMinutes, 1, 1440);
        DISPATCH_MAX_PUSH_TARGETS = B.comment(
                        "Bound on how many on-duty members a call pushes to",
                        "at once; nearest first.")
                .defineInRange("maxPushTargets", defaults.dispatchMaxPushTargets, 1, 64);
        DISPATCH_ENLISTED_MAX_RANK = B.comment(
                        "ENLISTED-band calls push to members at or below this",
                        "rank level (1=Trainee, 2=Guard).")
                .defineInRange("enlistedMaxRank", defaults.dispatchEnlistedMaxRank, 1,
                        com.dwurdy.straja.domain.model.Rank.COLONEL.level());
        DISPATCH_RETENTION_LIMIT = B.comment(
                        "How many closed/expired calls are retained before the",
                        "oldest terminal records are pruned on tick.")
                .defineInRange("retentionLimit", defaults.dispatchRetentionLimit, 10, 10000);
        B.pop();

        B.push("emergency");
        EMERGENCY_URGENCY_TTL = B.comment(
                        "Minutes an urgency call stays live; members logging in while",
                        "it is live still receive it.")
                .defineInRange("urgencyTtlMinutes", defaults.emergencyUrgencyTtlMinutes, 1, 1440);
        EMERGENCY_PAY_MULTIPLIER = B.comment(
                        "Default hazard-pay multiplier applied to hourly wages while",
                        "the emergency mode is active.")
                .defineInRange("payMultiplier", defaults.emergencyPayMultiplier, 1.0, 100.0);
        EMERGENCY_MAX_PAY_MULTIPLIER = B.comment(
                        "Upper clamp for the hazard-pay multiplier a Commissioner may set.")
                .defineInRange("maxPayMultiplier", defaults.emergencyMaxPayMultiplier, 1.0, 100.0);
        EMERGENCY_PATROL_ROUNDS = B.comment(
                        "Default full route laps required per patrol shift started",
                        "while the emergency mode is active.")
                .defineInRange("patrolRounds", defaults.emergencyPatrolRounds, 1, 100);
        EMERGENCY_MAX_PATROL_ROUNDS = B.comment(
                        "Upper clamp for required patrol rounds a Commissioner may set.")
                .defineInRange("maxPatrolRounds", defaults.emergencyMaxPatrolRounds, 1, 100);
        B.pop();

        B.push("quiz");
        QUIZ_ENABLED = B.comment(
                        "New members take an exam at the Instructor.",
                        "false: the Instructor lets every applicant start as a Trainee. Exams for promotions are not affected.")
                .define("enabled", defaults.quizEnabled);
        QUIZ_PASS_THRESHOLD = B.comment(
                        "Correct answers needed to pass the admission quiz.",
                        "Questions are asked in the configured order; a failed",
                        "attempt applies quizCooldownMinutes and restarts from the",
                        "first question. Clamped to the configured bank size.")
                .defineInRange("passThreshold", defaults.quizPassThreshold, 1, 64);
        QUIZ_QUESTIONS = B.comment(
                        "Recruitment quiz questions asked by the trainer, in order.",
                        "Entries: \"id|minRank|question|answer1;answer2\"; any listed answer accepts.")
                .defineListAllowEmpty(List.of("questions"),
                        StrajaPolicies.formatQuiz(defaults.quiz),
                        StrajaServerConfig::isQuizEntry);
        TRAINING_QUIZ_QUESTIONS = B.comment(
                        "Training questions asked on promotion/kit progression.",
                        "Same entry format as questions.")
                .defineListAllowEmpty(List.of("trainingQuestions"),
                        StrajaPolicies.formatQuiz(defaults.trainingQuiz),
                        StrajaServerConfig::isQuizEntry);
        B.pop();

        B.push("jailer");
        JAILER_NAME = B.comment(
                        "Name of the jailer.")
                .define("name", defaults.jailerName);
        JAILER_GUARD_IMMUNITY = B.comment(
                        "When true, on-duty guards cannot damage the jailer.")
                .define("guardImmunity", defaults.jailerGuardImmunity);
        JAILER_ASSAULT_WOUNDED = B.comment(
                        "Reward for catching a player who hurt the jailer, in base units.")
                .defineInRange("assaultWoundedReward",
                defaults.jailerAssaultWoundedAmount, 0, 1000000);
        JAILER_ASSAULT_KILLED = B.comment(
                        "Reward for catching a player who killed the jailer, in base units.")
                .defineInRange("assaultKilledReward",
                defaults.jailerAssaultKilledAmount, 0, 1000000);
        JAILER_ASSAULT_SENTENCE_DAYS = B.comment(
                        "Sentence for attacking the jailer, in days (see prison.activeMinutesPerMinecraftDay).")
                .defineInRange("assaultSentenceDays",
                defaults.jailerAssaultSentenceDays, 1, 365);
        JAILER_ASSAULT_MISSION_MAX_ASSIGNEES = B.comment(
                        "How many guards may hunt a player who attacked the jailer.")
                .defineInRange("assaultMissionMaxAssignees",
                defaults.jailerAssaultMissionMaxAssignees, 1, 64);
        B.pop();

        B.push("reputation");
        REPUTATION_ENABLED = B.comment(
                        "Straja keeps a reputation score for each player.")
                .define("enabled", defaults.reputationEnabled);
        REPUTATION_MIN_SCORE = B.comment(
                        "Lowest possible score.")
                .defineInRange("minScore", defaults.reputationMinScore, -100000, 0);
        REPUTATION_MAX_SCORE = B.comment(
                        "Highest possible score.")
                .defineInRange("maxScore", defaults.reputationMaxScore, 0, 100000);
        REPUTATION_ORDINARY_KILL_DELTA = B.comment(
                        "Score change for killing a player.")
                .defineInRange(
                "ordinaryKillDelta", defaults.reputationOrdinaryKillDelta, -100000, 0);
        REPUTATION_RESTRAINED_KILL_DELTA = B.comment(
                        "Score change for killing a tied or cuffed player.")
                .defineInRange(
                "restrainedKillDelta", defaults.reputationRestrainedKillDelta, -100000, 0);
        REPUTATION_KILL_ON_DUTY_GUARD_DELTA = B.comment(
                        "Score change for killing a guard on duty.")
                .defineInRange(
                "killOnDutyGuardDelta", defaults.reputationKillOnDutyGuardDelta, -100000, 0);
        REPUTATION_JAILER_KILL_DELTA = B.comment(
                        "Score change for killing the jailer.")
                .defineInRange(
                "jailerKillDelta", defaults.reputationJailerKillDelta, -100000, 0);
        REPUTATION_JAILER_ASSAULT_DELTA = B.comment(
                        "Score change for hurting the jailer.")
                .defineInRange(
                "jailerAssaultDelta", defaults.reputationJailerAssaultDelta, -100000, 0);
        REPUTATION_GUARD_EXECUTION_DELTA = B.comment(
                        "Score change for a guard who kills a player in custody.")
                .defineInRange(
                "guardExecutionDelta", defaults.reputationGuardExecutionDelta, -100000, 0);
        REPUTATION_PRISON_ESCAPE_DELTA = B.comment(
                        "Score change for escaping from prison.")
                .defineInRange(
                "prisonEscapeDelta", defaults.reputationPrisonEscapeDelta, -100000, 0);
        REPUTATION_CUSTODY_ESCAPE_DELTA = B.comment(
                        "Score change for escaping from a guard.")
                .defineInRange(
                "custodyEscapeDelta", defaults.reputationCustodyEscapeDelta, -100000, 0);
        REPUTATION_FINE_REFUSAL_DELTA = B.comment(
                        "Score change for refusing a fine.")
                .defineInRange(
                "fineRefusalDelta", defaults.reputationFineRefusalDelta, -100000, 0);
        REPUTATION_SENTENCE_COMPLETION_DELTA = B.comment(
                        "Score change for serving a whole sentence.")
                .defineInRange(
                "sentenceCompletionDelta", defaults.reputationSentenceCompletionDelta, 0, 100000);
        REPUTATION_PRISON_TASK_DELTA = B.comment(
                        "Score change for a finished task in prison.")
                .defineInRange(
                "prisonTaskDelta", defaults.reputationPrisonTaskDelta, 0, 100000);
        REPUTATION_PRISON_TASK_CAP = B.comment(
                        "Most score one sentence can earn through tasks.")
                .defineInRange(
                "prisonTaskCap", defaults.reputationPrisonTaskCap, 0, 100000);
        REPUTATION_FINE_PAYMENT_DELTA = B.comment(
                        "Score change for paying a fine.")
                .defineInRange(
                "finePaymentDelta", defaults.reputationFinePaymentDelta, 0, 100000);
        RECRUITMENT_MIN_REPUTATION = B.comment(
                        "Lowest score a player needs to join the guard.")
                .defineInRange(
                "recruitmentMinReputation", defaults.recruitmentMinReputation, -100000, 100000);
        LAWFUL_HOSTILITY_WINDOW_SECONDS = B.comment(
                        "Seconds after being attacked in which killing the attacker counts as self-defence.")
                .defineInRange(
                "lawfulHostilityWindowSeconds", defaults.lawfulHostilityWindowSeconds, 1, 3600);
        B.pop();

        B.push("equipment");
        KITS = B.comment(
                        "Permanent rank kits granted at rank-up; gear is owned, never reclaimed.",
                        "Entries: \"rank=itemId,count\"; one entry per item.",
                        "An empty or fully malformed list falls back to the built-in defaults.")
                .defineListAllowEmpty(List.of("kits"),
                        StrajaPolicies.formatKits(defaults.kits),
                        () -> "1=minecraft:iron_sword,1", StrajaServerConfig::isKitEntry);
        FOOD_ITEM = B.comment(
                        "Item id of the food ration guards get.")
                .define("foodItem", defaults.foodItem, StrajaServerConfig::isItemId);
        FOOD_AMOUNT = B.comment(
                        "How many of it they get.")
                .defineInRange("foodAmount", defaults.foodAmount, 1, 64);
        B.pop();

        B.push("armory");
        ARMORY_STOCK = B.comment(
                        "Armorer NPC coin stock (rank-gated gear sold for Bronze coins).",
                        "Entries: \"key|itemId|count|priceBronze|minRank\".")
                .defineListAllowEmpty(List.of("stock"),
                        StrajaPolicies.formatArmoryItems(defaults.armoryStock),
                        StrajaServerConfig::isArmoryEntry);
        ARMORY_RESERVES = B.comment(
                        "Armorer NPC reserve gear priced in requisition points (spendable merit).",
                        "Entries: \"key|itemId|count|pointsCost|minRank\".")
                .defineListAllowEmpty(List.of("reserves"),
                        StrajaPolicies.formatArmoryItems(defaults.armoryReserves),
                        StrajaServerConfig::isArmoryEntry);
        B.pop();

        B.push("merit");
        PROMOTION_BONUS_HOURS = B.comment(
                        "Rank-up bonus credited to unpaid salary, in hours of the new rank's wage.")
                .defineInRange("promotionBonusHours", 5, 0, 720);
        REQUISITION_POINTS_PER_BLOCK = B.comment(
                        "Requisition points (spendable merit) earned per service block.")
                .defineInRange("requisitionPointsPerBlock", 1, 0, 1000);
        DEMOTION_SERVICE_BLOCK_COST = B.comment(
                        "Service blocks docked on demotion (clamped at zero).")
                .defineInRange("demotionServiceBlockCost", 30, 0, 100000);
        SUSPENSION_REQUISITION_COST = B.comment(
                        "Requisition points docked on suspension (clamped at zero).")
                .defineInRange("suspensionRequisitionCost", 20, 0, 100000);
        B.pop();

        B.push("trainer");
        TRAINING_MANUAL_ITEM = B.comment(
                        "Physical theory manual the trainer hands to recruits and guards.")
                .define("manualItem", defaults.trainingManualItem, StrajaServerConfig::isItemId);
        B.pop();

        B.push("commands");
        COMMAND_ADMIN_LEVEL = B.comment(
                        "Operator level for the commands of admins and for the guard's leadership (/straja help admin lists them).",
                        "Players with the matching permission node do not need it, see README.")
                .defineInRange("adminLevel", defaults.commandAdminLevel, 2, 4);
        COMMAND_SETUP_LEVEL = B.comment(
                        "Operator level for /straja setup, /straja config, /straja policy and other commands that change the server.",
                        "Set it to 2 to let command blocks use them.")
                .defineInRange("setupLevel", defaults.commandSetupLevel, 2, 4);
        B.pop();

        B.push("delegation");
        DELEGATION_ENABLED = B.comment(
                        "The commissioner can let requests be decided by standing orders or after a time.",
                        "false: every request waits for the commissioner.")
                .define("enabled", defaults.delegationEnabled);
        DELEGATION_SWEEP_SECONDS = B.comment(
                        "Seconds between two looks at the waiting requests.")
                .defineInRange("sweepSeconds", defaults.delegationSweepSeconds, 5, 3600);
        DELEGATION_TIMEOUT_HOURS = B.comment(
                        "Hours until a request is decided by itself, when the commissioner has not set another time.")
                .defineInRange("timeoutHours", defaults.delegationTimeoutHours, 1, 8760);
        B.pop();

        B.push("army");
        ARMY_ENABLED = B.comment(
                        "Members can join a military unit and take part in its operations.",
                        "false: nobody can join, and no operations are planned.")
                .define("enabled", defaults.armyEnabled);
        ARMY_AUTO_INTERVAL_MINUTES = B.comment(
                        "Minutes between two operations a unit gets by itself. 0: only officers plan them.")
                .defineInRange("autoIntervalMinutes", defaults.armyAutoIntervalMinutes, 0, 10080);
        ARMY_MUSTER_DELAY_MINUTES = B.comment(
                        "Minutes to sign up before an operation starts.")
                .defineInRange("musterDelayMinutes", defaults.armyMusterDelayMinutes, 0, 1440);
        ARMY_ACTIVE_WINDOW_MINUTES = B.comment(
                        "Minutes members have to report for an operation once it started.")
                .defineInRange("activeWindowMinutes", defaults.armyActiveWindowMinutes, 1, 1440);
        B.pop();

        B.push("whip");
        WHIP_DAMAGE = B.comment(
                        "Most damage one hit with the whip does to a player. 2.0 = one heart.")
                .defineInRange("damage", defaults.whipDamage, 0.0, 100.0);
        WHIP_KNOCKBACK = B.comment(
                        "How hard the whip pushes. 0: not at all.")
                .defineInRange("knockback", defaults.whipKnockback, 0.0, 10.0);
        B.pop();

        B.push("security");
        REQUIRE_REAL_COIN_PROVIDER_OUTSIDE_LOCAL = B.fileOnly(
                        "Outside local, an unavailable coin provider is logged as a failed",
                        "deployment gate at startup; coin operations fail closed regardless.")
                .define("requireRealCoinProviderOutsideLocal", true);
        REQUIRE_COMMISSIONER_UUID_OUTSIDE_LOCAL = B.fileOnly(
                        "Outside local, the commissioner is matched by the configured UUID only;",
                        "never by name; without a pinned UUID no commissioner exists.")
                .define("requireCommissionerUuidOutsideLocal", true);
        REQUIRE_DEBUG_DISABLED_OUTSIDE_LOCAL = B.fileOnly(
                        "Outside local, debug commands stay disabled while this gate is on,",
                        "regardless of debug.enabled/debug.localOnly.")
                .define("requireDebugDisabledOutsideLocal", true);
        B.pop();

        B.push("envelope");
        ENVELOPE_ENABLED = B.comment(
                        "Sends letters as sealed envelopes when the Envelope mod is installed.")
                .define("enabled", true);
        ENVELOPE_FALLBACK_TO_CHAT = B.comment(
                        "Shows the text in chat when an envelope cannot be delivered.")
                .define("fallbackToChat", true);
        ENVELOPE_MAX_BODY_LENGTH = B.comment(
                        "Longest letter, in characters.")
                .defineInRange("maxBodyLength", 900, 1, 32000);
        B.pop();

        B.push("archive");
        ARCHIVE_ENABLED = B.comment(
                        "The Archivist keeps folders and signed documents.")
                .define("enabled", true);
        ARCHIVE_COMMISSIONER_ALWAYS = B.comment(
                        "The commissioner can always open the archive.")
                .define("commissionerAlways", true);
        ARCHIVE_MAX_FOLDERS_PER_OWNER = B.comment(
                        "How many folders one member may own.")
                .defineInRange("maxFoldersPerOwner", 10, 1, 1000);
        ARCHIVE_MAX_SHEETS_PER_FOLDER = B.comment(
                        "How many sheets a folder may hold.")
                .defineInRange("maxSheetsPerFolder", 100, 1, 10000);
        ARCHIVE_MAX_CATALOG_PER_FOLDER = B.comment(
                        "How many entries the list of a folder may hold.")
                .defineInRange("maxCatalogEntriesPerFolder", 200, 1, 10000);
        ARCHIVE_MAX_TITLE_LENGTH = B.comment(
                        "Longest title, in characters.")
                .defineInRange("maxTitleLength", 80, 1, 1000);
        ARCHIVE_MAX_CONTENT_LENGTH = B.comment(
                        "Longest sheet, in characters.")
                .defineInRange("maxContentLength", 4000, 1, 100000);
        ARCHIVE_MAX_RECIPIENTS = B.comment(
                        "How many recipients a sheet may have.")
                .defineInRange("maxRecipients", 8, 1, 100);
        ARCHIVE_MAX_COPIES_PER_OPERATION = B.comment(
                        "How many copies can be made at once.")
                .defineInRange("maxCopiesPerOperation", 16, 1, 64);
        B.pop();

        B.push("rooms");
        ROOM_RETENTION_LIMIT = B.comment(
                        "How many staff rooms are kept.")
                .defineInRange("retentionLimit", 32, 1, 1024);
        ROOM_MAX_DIMENSION = B.comment(
                        "Longest side of a room or cell with its walls, in blocks.")
                .defineInRange("maxDimension", 8, 1, 64);
        ROOM_MAX_BLOCKS = B.comment(
                        "Largest room or cell with its walls, in blocks.")
                .defineInRange("maxBlocks", 512, 1, 65536);
        ROOM_WAITLIST_RETENTION_DAYS = B.comment(
                        "Real days a player stays on the waiting list for a room.")
                .defineInRange("waitlistRetentionDays", 30, 1, 365);
        ROOM_MIN_INTERIOR_X = B.comment(
                        "Smallest inside of a room or cell along X, in blocks.")
                .defineInRange("minInteriorX", defaults.roomMinInteriorX, 1, 32);
        ROOM_MIN_INTERIOR_Y = B.comment(
                        "Smallest inside of a room or cell in height, in blocks.")
                .defineInRange("minInteriorY", defaults.roomMinInteriorY, 1, 32);
        ROOM_MIN_INTERIOR_Z = B.comment(
                        "Smallest inside of a room or cell along Z, in blocks.")
                .defineInRange("minInteriorZ", defaults.roomMinInteriorZ, 1, 32);
        ROOM_REQUIRE_SINGLE_DOOR = B.comment(
                        "Rooms and cells must have exactly one standard two-block door.")
                .define("requireSingleDoor", defaults.roomRequireSingleDoor);
        ROOM_ALLOWED_ACCESS_BLOCKS = B.comment(
                        "Blocks (ids, #tags, modid:*, *) that count as wall although they are",
                        "not solid, such as iron bars. Empty: only solid blocks are wall.")
                .defineListAllowEmpty(List.of("allowedAccessBlocks"),
                        defaults.roomAllowedAccessBlocks, o -> o instanceof String);
        B.pop();

        B.push("fines");
        FINES_ENABLED = B.comment(
                        "Guards can write fines.")
                .define("enabled", true);
        APPEALS_ENABLED = B.comment(
                        "Players can appeal against a fine.")
                .define("appealsEnabled", true);
        FINE_ONLINE_DAYS_UNTIL_ESCALATION = B.comment(
                        "Unpaid fines turn into an arrest after this many days on the server (see minecraftDayMinutes).")
                .defineInRange("onlineDaysUntilEscalation", 14, 1, 365);
        FINE_MINECRAFT_DAY_MINUTES = B.comment(
                        "Minutes online that count as one of those days.")
                .defineInRange("minecraftDayMinutes", 20, 1, 1440);
        FINE_MAX_LAW_LENGTH = B.comment(
                        "Longest name of the broken law, in characters.")
                .defineInRange("maxLawLength", 80, 1, 1000);
        FINE_MAX_DESCRIPTION_LENGTH = B.comment(
                        "Longest description on a fine, in characters.")
                .defineInRange("maxDescriptionLength", 240, 1, 4000);
        FINE_PAYMENT_REQUIRES_RECEPTION = B.comment(
                        "Fines can only be paid near the Receptionist.")
                .define("paymentRequiresReception", true);
        APPEAL_DECISION_TIMEOUT_REAL_DAYS = B.comment(
                        "Real days the commissioner has to decide an appeal.")
                .defineInRange("appealDecisionTimeoutRealDays", 5, 1, 365);
        APPEAL_MAX_REASON_LENGTH = B.comment(
                        "Longest reason of an appeal, in characters.")
                .defineInRange("appealMaxReasonLength", 240, 1, 4000);
        APPEAL_MAX_PER_WINDOW = B.comment(
                        "How many appeals a player may file per window before they are blocked for a while.")
                .defineInRange("appealMaxPerWindow", 5, 1, 100);
        APPEAL_ABUSE_WINDOW_DAYS = B.comment(
                        "Length of that window, in real days.")
                .defineInRange("appealAbuseWindowRealDays", 30, 1, 365);
        APPEAL_ABUSE_BLOCK_DAYS = B.comment(
                        "Real days a player who files too many appeals is blocked.")
                .defineInRange("appealAbuseBlockRealDays", 7, 0, 365);
        FINE_ESCALATION_MISSION_MINUTES = B.comment(
                        "Minutes guards have to bring in a player with an overdue fine.")
                .defineInRange("escalationMissionMinutes", 30, 1, 10080);
        FINE_ALLOWED_AMOUNTS = B.comment(
                        "Fine amounts a draft may select, in coins.")
                .defineListAllowEmpty(List.of("allowedAmounts"),
                        defaults.fineAllowedAmounts,
                        o -> o instanceof Integer i && i > 0);
        SENTENCE_DAYS_BY_AMOUNT = B.comment(
                        "Prison sentence days imposed when an unpaid fine escalates,",
                        "keyed by fine amount. Entries: \"amount=days\".")
                .defineListAllowEmpty(List.of("sentenceDaysByAmount"),
                        StrajaPolicies.formatIntMap(defaults.sentenceDaysByAmount),
                        StrajaServerConfig::isIntMapEntry);
        B.pop();

        B.push("prison");
        PRISON_ENABLED = B.comment(
                        "Cells, sentences and everything that belongs to them.")
                .define("enabled", true);
        PRISON_MAX_CELLS = B.comment(
                        "How many cells a server may have.")
                .defineInRange("maxCells", 32, 1, 1024);
        PRISON_ACTIVE_MINUTES_PER_DAY = B.comment(
                        "Minutes online that count as one day of a sentence.")
                .defineInRange("activeMinutesPerMinecraftDay", 20, 1, 1440);
        PRISON_DEFAULT_SENTENCE_DAYS = B.comment(
                        "Sentence when nothing else sets one, in days.")
                .defineInRange("defaultSentenceDays", 1, 1, 365);
        PRISON_AFK_GRACE_SECONDS = B.comment(
                        "Seconds a prisoner may stand still before the time stops counting. At least 10 are used.")
                .defineInRange("afkGraceSeconds", 60, 5, 3600);
        PRISON_MAX_SENTENCE_DAYS = B.comment(
                        "Longest sentence, in days.")
                .defineInRange("maxSentenceDays", 7, 1, 365);
        PRISON_ARREST_RADIUS = B.comment(
                        "How close the prisoner must be to the arrest point or guard, in blocks.")
                .defineInRange("arrestRadius", 6, 1, 64);
        PRISON_RETENTION_LIMIT = B.comment(
                        "How many finished sentences are kept.")
                .defineInRange("retentionLimit", 32, 1, 10000);
        ESCORT_TETHER_RADIUS = B.comment(
                        "How far an escorted prisoner may drift from the guard before being pulled along, in blocks.")
                .defineInRange("escortTetherRadius", 4.5, 1.0, 64.0);
        ESCORT_GATE_BYPASS_RADIUS = B.comment(
                        "An escorted prisoner this close to the guard passes checkpoints, in blocks.")
                .defineInRange("escortGateBypassRadius", 3.0, 1.0, 32.0);
        ESCORT_TELEPORT_DISTANCE = B.comment(
                        "An escorted prisoner further away than this is teleported to the guard, in blocks.")
                .defineInRange("escortTeleportDistance", 14.0, 4.0, 128.0);
        LOCKER_CHESTS_PER_PRISONER = B.comment(
                        "How many locker chests keep the things of one prisoner.")
                .defineInRange("lockerChestsPerPrisoner", 2, 1, 8);
        CELL_TAMPER_SECONDS = B.comment(
                        "Seconds of uninterrupted channel before bolt cutters",
                        "open a cell lock.")
                .defineInRange("cellTamperSeconds", defaults.cellTamperSeconds, 1, 600);
        CELL_TAMPER_QUICK_SECONDS = B.comment(
                        "Seconds for the crowbar on a WEAK-tier cell lock.")
                .defineInRange("cellTamperQuickSeconds", defaults.cellTamperQuickSeconds, 1, 600);
        CELL_TAMPER_RANGE = B.comment(
                        "Max distance the breaker may drift from the door",
                        "mid-channel before the attempt fails.")
                .defineInRange("cellTamperRange", defaults.cellTamperRange, 1.0, 64.0);
        CELL_BROKEN_MINUTES = B.comment(
                        "Minutes a sprung lock stays broken; until then the",
                        "door does not hold anyone.")
                .defineInRange("cellBrokenMinutes", defaults.cellBrokenMinutes, 1, 1440);
        B.pop();

        B.push("manhunt");
        MANHUNT_ENABLED = B.comment(
                        "A prison break starts a manhunt with hints about where the runners are.",
                        "false: the runners get an arrest warrant at once.")
                .define("enabled", defaults.manhuntEnabled);
        MANHUNT_GUARD_DETECT_RADIUS = B.comment(
                        "Tamper fails when an on-duty guard stands within this",
                        "radius of the cell door; presence is the counterplay.")
                .defineInRange("guardDetectRadius", defaults.manhuntGuardDetectRadius, 1.0, 128.0);
        MANHUNT_MINUTES = B.comment(
                        "Minutes an active hunt runs before cooling into",
                        "standing arrest warrants.")
                .defineInRange("minutes", defaults.manhuntMinutes, 1, 1440);
        MANHUNT_HINT_SECONDS = B.comment(
                        "Seconds between hunter position hints.")
                .defineInRange("hintSeconds", defaults.manhuntHintSeconds, 5, 3600);
        MANHUNT_HINT_BASE_RADIUS = B.comment(
                        "Base fuzz radius for hints in blocks; hints never",
                        "pinpoint closer than this.")
                .defineInRange("hintBaseRadius", defaults.manhuntHintBaseRadius, 0, 4096);
        MANHUNT_HINT_GROWTH_PER_MINUTE = B.comment(
                        "Extra hint fuzz per elapsed minute; hints degrade",
                        "with age.")
                .defineInRange("hintGrowthPerMinute", defaults.manhuntHintGrowthPerMinute, 0.0, 512.0);
        MANHUNT_RECAPTURE_PENALTY_DAYS = B.comment(
                        "Extra sentence days a recaptured manhunt runner serves.")
                .defineInRange("recapturePenaltyDays", defaults.manhuntRecapturePenaltyDays, 0, 365);
        MANHUNT_RETENTION_LIMIT = B.comment(
                        "How many finished manhunts are kept.")
                .defineInRange("retentionLimit", defaults.manhuntRetentionLimit, 1, 10000);
        B.pop();

        B.push("transfer");
        TRANSFER_RIDE_ENABLED = B.comment(
                        "Ordered camp transfers become escorted rides: a real",
                        "escort walks the chained prisoner through declared",
                        "risk zones. False restores instant teleport transfer.")
                .define("rideEnabled", defaults.transferRideEnabled);
        TRANSFER_MIN_RIDE_BLOCKS = B.comment(
                        "Origin-to-destination hops shorter than this stay",
                        "instant; same-station moves are not rides.")
                .defineInRange("minRideBlocks", defaults.transferMinRideBlocks, 0.0, 100000.0);
        TRANSFER_ESCORT_WAIT_MINUTES = B.comment(
                        "Minutes an unclaimed ride waits for an escort before",
                        "the prisoner returns to custody.")
                .defineInRange("escortWaitMinutes", defaults.transferEscortWaitMinutes, 1, 240);
        TRANSFER_MAX_ESCORTS = B.comment(
                        "Escorts paid per ride; the lead plus co-escorts",
                        "who join before delivery.")
                .defineInRange("maxEscorts", defaults.transferMaxEscorts, 1, 16);
        TRANSFER_WALK_BLOCKS_PER_HOUR = B.comment(
                        "Assumed escort speed feeding the transport reward's",
                        "estimated-hours term of the mission budget formula.")
                .defineInRange("walkBlocksPerHour", defaults.transferWalkBlocksPerHour, 100.0, 1000000.0);
        TRANSFER_RISK_MULTIPLIER = B.comment(
                        "Risk multiplier on the escort transport reward;",
                        "rides through risk zones can go wrong.")
                .defineInRange("riskMultiplier", defaults.transferRiskMultiplier, 0.1, 100.0);
        TRANSFER_RETENTION_LIMIT = B.comment(
                        "How many finished transfers are kept.")
                .defineInRange("retentionLimit", defaults.transferRetentionLimit, 1, 10000);
        B.pop();

        B.push("escape");
        ESCAPE_DIGGING_ENABLED = B.comment(
                        "Prisoners can dig through the walls of a cell. tunnelBlocks says which blocks give way.")
                .define("diggingEnabled", defaults.escapeDiggingEnabled);
        ESCAPE_LOCK_BREAKING_ENABLED = B.comment(
                        "Cell doors can be forced with bolt cutters, crowbar or lockpick.")
                .define("lockBreakingEnabled", defaults.escapeLockBreakingEnabled);
        ESCAPE_BRIBES_ENABLED = B.comment(
                        "Prisoners can offer guards a bribe.")
                .define("bribesEnabled", defaults.escapeBribesEnabled);
        ESCAPE_DISGUISE_ENABLED = B.comment(
                        "A prisoner who carries a guard uniform can walk out unnoticed for a while.")
                .define("disguiseEnabled", defaults.escapeDisguiseEnabled);
        ESCAPE_DIG_CLICKS = B.comment(
                        "Swings needed to dig one tunnel block inside a cell.")
                .defineInRange("digClicks", defaults.escapeDigClicks, 1, 1000);
        ESCAPE_DIG_COOLDOWN_MS = B.comment(
                        "Minimum milliseconds between counted dig swings.")
                .defineInRange("digCooldownMs", defaults.escapeDigCooldownMs, 0, 600000);
        ESCAPE_TUNNEL_BLOCKS = B.comment(
                        "Blocks (ids, #tags, modid:*, *) a prisoner can dig through in a cell.")
                .defineListAllowEmpty(List.of("tunnelBlocks"),
                        new ArrayList<>(defaults.escapeTunnelBlocks),
                        StrajaServerConfig::isNonBlankString);
        CELL_PICK_SECONDS = B.comment(
                        "Seconds the lockpick channel takes; faster than",
                        "the heavy tools, but strong locks can jam on it.")
                .defineInRange("cellPickSeconds", defaults.cellPickSeconds, 1, 600);
        CELL_PICK_JAM_PERCENT = B.comment(
                        "Percent chance a STANDARD lock jams on a completed pick.")
                .defineInRange("cellPickJamPercent", defaults.cellPickJamPercent, 0, 100);
        CELL_JAMMED_MINUTES = B.comment(
                        "Minutes a jammed lock refuses all tamper attempts.")
                .defineInRange("cellJammedMinutes", defaults.cellJammedMinutes, 1, 10080);
        CELL_PICK_OPEN_MINUTES = B.comment(
                        "Minutes a picked lock stays open; shorter than a",
                        "broken lock, the quiet option costs endurance.")
                .defineInRange("cellPickOpenMinutes", defaults.cellPickOpenMinutes, 1, 720);
        BRIBE_POST_PRICE = B.comment(
                        "Default bronze price a corruptible post charges to",
                        "look away; posts can set their own.")
                .defineInRange("bribePostPrice", defaults.bribePostPrice, 1, 100000);
        BRIBE_RADIUS = B.comment(
                        "Reach of a bribe offer to a player guard or a",
                        "declared corruptible post.")
                .defineInRange("bribeRadius", defaults.bribeRadius, 1.0, 64.0);
        BRIBE_DOOR_OPEN_SECONDS = B.comment(
                        "Seconds a bribed post or guard leaves the cell open.")
                .defineInRange("bribeDoorOpenSeconds", defaults.bribeDoorOpenSeconds, 5, 3600);
        BRIBE_OFFER_MS = B.comment(
                        "Milliseconds a player-guard bribe offer stays pending.")
                .defineInRange("bribeOfferMs", defaults.bribeOfferMs, 5000, 600000);
        BRIBE_NPC_ACCEPT_PERCENT = B.comment(
                        "Percent of NPC officers whose trait accepts a coin bribe;",
                        "honesty is a stable per-officer trait, not a roll.")
                .defineInRange("npcBribeAcceptPercent", defaults.npcBribeAcceptPercent, 0, 100);
        BLEND_GRACE_SECONDS = B.comment(
                        "Seconds a uniformed walk-out stays unflagged before",
                        "the alarm fires; real guards in radius blow it.")
                .defineInRange("blendGraceSeconds", defaults.blendGraceSeconds, 5, 3600);
        CONTRABAND_ITEMS = B.comment(
                        "Items (ids, #tags, modid:*, *) taken by cell inspection and on",
                        "detection; lockpicks, heavy tools, the uniform.")
                .defineListAllowEmpty(List.of("contrabandItems"),
                        new ArrayList<>(defaults.contrabandItems),
                        StrajaServerConfig::isNonBlankString);
        TUNNEL_FOUND_PENALTY_MINUTES = B.comment(
                        "Minutes added to the digger's sentence when an",
                        "inspection or a fill finds their tunnel.")
                .defineInRange("tunnelFoundPenaltyMinutes", defaults.tunnelFoundPenaltyMinutes, 0, 10080);
        INSPECTION_RADIUS = B.comment(
                        "Guard inspection reach; the cell door must be this",
                        "close for /straja inspect to search it.")
                .defineInRange("inspectionRadius", defaults.inspectionRadius, 1.0, 32.0);
        ESCAPE_RETENTION_LIMIT = B.comment(
                        "Bound on retained tunnel records; oldest discovered",
                        "are pruned on the escape tick.")
                .defineInRange("retentionLimit", defaults.escapeRetentionLimit, 10, 100000);
        B.pop();

        B.push("jobs");
        JOBS_ENABLED = B.comment(
                        "Prisoners can work for pay at the job posts.")
                .define("enabled", defaults.jobsEnabled);
        JOBS_TRADE_ENABLED = B.comment(
                        "Prisoners can trade with each other and sign IOUs.")
                .define("tradeEnabled", defaults.jobsTradeEnabled);
        JOB_DEFS = B.comment(
                        "Posted camp job quotas, one per line:",
                        "id|label|item:count+item:count|pay|standing|cooldownSeconds")
                .defineListAllowEmpty(List.of("defs"),
                        new ArrayList<>(defaults.jobDefs),
                        StrajaServerConfig::isNonBlankString);
        TRADE_OFFER_MS = B.comment(
                        "Milliseconds a prisoner market offer waits for an",
                        "answer before it lapses.")
                .defineInRange("tradeOfferMs", defaults.tradeOfferMs, 5000, 600000);
        STANDING_TUNNEL_PENALTY = B.comment(
                        "Standing lost when a digger's tunnel is discovered.")
                .defineInRange("standingTunnelPenalty", defaults.standingTunnelPenalty, 0, 1000);
        STANDING_JAM_PENALTY = B.comment(
                        "Standing lost when a traced lock jam names the actor.")
                .defineInRange("standingJamPenalty", defaults.standingJamPenalty, 0, 1000);
        INSPECTION_CALL_INTERVAL_MINUTES = B.comment(
                        "Minutes between routine cell-inspection dispatch",
                        "calls; 0 disables the quota pressure.")
                .defineInRange("inspectionCallIntervalMinutes",
                        defaults.inspectionCallIntervalMinutes, 0, 10080);
        JOB_RETENTION_LIMIT = B.comment(
                        "Bound on retained job runs and settled trades.")
                .defineInRange("retentionLimit", defaults.jobRetentionLimit, 10, 100000);
        B.pop();

        B.push("parole");
        PAROLE_ENABLED = B.comment(
                        "Prisoners can ask to be released early.",
                        "false: no new requests. Requests and paroles that already run go on to their end.")
                .define("enabled", defaults.paroleEnabled);
        PAROLE_MIN_STANDING = B.comment(
                        "Standing needed before a prisoner may file.")
                .defineInRange("minStanding", defaults.paroleMinStanding, 0, 100000);
        PAROLE_MIN_SERVED_PERCENT = B.comment(
                        "Percent of active sentence time already served.")
                .defineInRange("minServedPercent", defaults.paroleMinServedPercent, 0, 100);
        PAROLE_CLEAN_HOURS = B.comment(
                        "Hours with no escape flag before parole is eligible.")
                .defineInRange("cleanHours", defaults.paroleCleanHours, 0, 100000);
        PAROLE_OBJECTION_MINUTES = B.comment(
                        "Minutes online victims get to object at a hearing.")
                .defineInRange("objectionMinutes", defaults.paroleObjectionMinutes, 0, 1440);
        PAROLE_REFUSAL_COOLDOWN_HOURS = B.comment(
                        "Hours a DENIED prisoner waits before refiling.")
                .defineInRange("refusalCooldownHours", defaults.paroleRefusalCooldownHours, 0, 100000);
        PAROLE_LENGTH_HOURS = B.comment(
                        "Hours a parolee stays under conditions.")
                .defineInRange("lengthHours", defaults.paroleLengthHours, 1, 100000);
        PAROLE_CHECK_IN_HOURS = B.comment(
                        "Hours between required parolee check-ins.")
                .defineInRange("checkInHours", defaults.paroleCheckInHours, 1, 100000);
        PAROLE_BAIL_AMOUNT = B.comment(
                        "Labor-account bail a CONDITIONAL outcome demands.")
                .defineInRange("bailAmount", defaults.paroleBailAmount, 0, 1000000);
        PAROLE_CONDITIONAL_HOURS = B.comment(
                        "Hours a CONDITIONAL decision waits for settlement.")
                .defineInRange("conditionalHours", defaults.paroleConditionalHours, 1, 100000);
        B.pop();

        B.push("audit");
        AUDIT_ENABLED = B.comment(
                        "Keeps a log of what members and admins do.")
                .define("enabled", true);
        AUDIT_RETENTION_LIMIT = B.comment(
                        "How many log entries are kept.")
                .defineInRange("retentionLimit", 500, 10, 100000);
        B.pop();

        B.push("complaints");
        COMPLAINTS_ENABLED = B.comment(
                        "Players can file complaints at the Receptionist.")
                .define("enabled", true);
        COMPLAINT_MAX_DESCRIPTION_LENGTH = B.comment(
                        "Longest description of a complaint, in characters.")
                .defineInRange("maxDescriptionLength", 400, 1, 4000);
        COMPLAINT_MAX_EVIDENCE_LENGTH = B.comment(
                        "Longest evidence text of a complaint, in characters.")
                .defineInRange("maxEvidenceLength", 400, 1, 4000);
        COMPLAINT_MAX_ACTIVE_PER_COMPLAINANT = B.comment(
                        "How many open complaints one player may have.")
                .defineInRange("maxActivePerComplainant", 3, 1, 100);
        COMPLAINT_MAX_PARTICIPANTS = B.comment(
                        "How many guards may work on one complaint.")
                .defineInRange("maxParticipants", 4, 1, 100);
        COMPLAINT_DEFAULT_SEVERITY = B.comment(
                        "Severity of a new complaint, 1 (low) to 4 (grave).")
                .defineInRange("defaultSeverity",
                defaults.complaintDefaultSeverity, 1, 4);
        COMPLAINT_MAX_REWARD = B.comment(
                        "Highest reward for solving a complaint, in base units.")
                .defineInRange("maxReward", 250, 0, 1000000);
        COMPLAINT_MAX_REWARD_PER_REVIEWER_PER_DAY = B.comment(
                        "Most complaint rewards one reviewer may approve per day, in base units.")
                .defineInRange("maxRewardPerReviewerPerDay", 1000, 0, 1000000);
        COMPLAINT_SLA_DAYS = B.comment(
                        "Real days until an unanswered complaint goes to the commissioner.")
                .defineInRange("slaDays", 7, 1, 3650);
        COMPLAINT_REWARD_BY_SEVERITY = B.comment(
                        "Investigator reward per complaint severity.",
                        "Entries: \"severity=coins\".")
                .defineListAllowEmpty(List.of("rewardBySeverity"),
                        StrajaPolicies.formatIntMap(defaults.complaintRewardBySeverity),
                        StrajaServerConfig::isIntMapEntry);
        B.pop();

        B.push("debug");
        DEBUG_ENABLED = B.fileOnly("Master switch for /straja debug *. Set false in production.")
                .define("enabled", true);
        DEBUG_LOCAL_ONLY = B.fileOnly("Restricts /straja debug * to the local environment.")
                .define("localOnly", true);
        DEBUG_REVEAL_QUIZ_ANSWERS = B.fileOnly(
                        "/straja debug may show the answers of the exam.")
                .define("revealQuizAnswers", true);
        DEBUG_ALLOW_GRANT_RANK = B.fileOnly(
                        "/straja debug may give ranks.")
                .define("allowGrantRank", true);
        DEBUG_ALLOW_COMMISSIONER_OVERRIDE = B.fileOnly(
                        "/straja debug may act as the commissioner.")
                .define("allowCommissionerOverride", true);
        B.pop();

        B.push("testing");
        TEST_COMMANDS_ENABLED = B.fileOnly(
                        "Enables /straja test * (virtual players). Local environments only;",
                        "the flag has no effect when environment is not \"local\".")
                .define("enableTestCommands", false);
        B.pop();

        AFTER_RESTART = B.settingsAfterRestart();
        FILE_ONLY = B.settingsFileOnly();
        LIMITS = B.limits();
        SPEC = B.build();
    }

    private StrajaServerConfig() {}

    private static volatile java.nio.file.Path file;
    private static volatile net.minecraftforge.fml.config.ModConfig loaded;

    /**
     * Remembers which file is in use: the world's own copy in {@code serverconfig/}
     * wins over {@code config/}. A client also gets here with the settings of the
     * server it joined; those have no file.
     */
    public static void onLoaded(net.minecraftforge.fml.event.config.ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) return;
        loaded = event.getConfig();
        try {
            file = event.getConfig().getFullPath();
        } catch (IllegalStateException | ClassCastException noFile) {
            file = null;
        }
    }

    /**
     * Changes settings while the server runs. Forge writes the file in place on
     * every {@code ConfigValue.set} and reads it again when it changes. A busy
     * server can read a half written file, take it for a broken one and put
     * every setting back to its default. Here the new file appears in one step.
     */
    static void write(java.util.Map<ForgeConfigSpec.ConfigValue<Object>, Object> values) {
        var current = file;
        if (current == null) {
            values.forEach(ForgeConfigSpec.ConfigValue::set);
            return;
        }
        values.forEach((setting, value) -> {
            var path = setting.getPath();
            // Only the file itself is written on every change; a section inside it is not.
            com.electronwill.nightconfig.core.Config section =
                    loaded.getConfigData().get(path.subList(0, path.size() - 1));
            section.set(path.get(path.size() - 1), value);
            setting.clearCache();
        });
        var next = current.resolveSibling(current.getFileName() + ".new");
        try {
            java.nio.file.Files.writeString(next, com.electronwill.nightconfig.toml.TomlFormat.instance()
                    .createWriter().writeToString(loaded.getConfigData()));
            java.nio.file.Files.move(next, current, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.io.IOException notSaved) {
            throw new java.io.UncheckedIOException(notSaved);
        }
    }

    @SuppressWarnings("unchecked")
    private static ForgeConfigSpec.ConfigValue<Object> untyped(ForgeConfigSpec.ConfigValue<?> value) {
        return (ForgeConfigSpec.ConfigValue<Object>) value;
    }

    /** The file in use, short enough to show: {@code config/straja-server.toml}. */
    public static String fileName() {
        var current = file;
        if (current == null) return "straja-server.toml";
        return current.getParent().getFileName() + "/" + current.getFileName();
    }

    /** False on a client that plays on somebody else's server. */
    public static boolean isOwnFile() {
        return file != null;
    }

    /**
     * Pins the commissioner identity into this server config; the
     * authoritative {@code straja-server.toml} identity section. Both values
     * land in a single {@code save()} so the file never carries a UUID with a
     * stale name; the return value is a readback so callers can surface a
     * persisted-vs-volatile warning.
     */
    public static boolean pinCommissioner(String uuid, String name) {
        var identity = new java.util.LinkedHashMap<ForgeConfigSpec.ConfigValue<Object>, Object>();
        identity.put(untyped(COMMISSIONER_UUID), uuid);
        identity.put(untyped(COMMISSIONER_NAME), name);
        write(identity);
        return uuid.equals(COMMISSIONER_UUID.get());
    }

    /** Maps the loaded ForgeConfigSpec values into the domain policy object. */
    public static com.dwurdy.straja.domain.model.StrajaPolicies toPolicies() {
        var p = new com.dwurdy.straja.domain.model.StrajaPolicies();
        StrajaLanguage.activate(LANGUAGE.get(), net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get());
        p.commissionerName = COMMISSIONER_NAME.get();
        p.commissionerUuid = COMMISSIONER_UUID.get();
        p.commissionerTitle = COMMISSIONER_TITLE.get();
        p.nativeFactionMaxLength = NATIVE_FACTION_MAX_LENGTH.get();
        p.requireUuid = REQUIRE_UUID.get();
        p.allowNameFallback = ALLOW_NAME_FALLBACK.get();
        p.environment = ENVIRONMENT.get();
        p.npcProviderMode = NPC_PROVIDER_MODE.get();
        p.npcDebugTextEnabled = NPC_DEBUG_TEXT_ENABLED.get();
        p.npcSoldierCoinsMin = NPC_SOLDIER_COINS_MIN.get();
        p.npcSoldierCoinsMax = NPC_SOLDIER_COINS_MAX.get();
        p.npcSoldierXp = NPC_SOLDIER_XP.get();
        p.discordWebhookUrl = DISCORD_WEBHOOK_URL.get();

        p.checkpointUnlockMinutes = CHECKPOINT_UNLOCK_MINUTES.get();
        p.checkpointDeadlineMinutes = CHECKPOINT_DEADLINE_MINUTES.get();
        p.patrolMinCheckpoints = PATROL_MIN_CHECKPOINTS.get();
        p.patrolRounds = PATROL_ROUNDS.get();
        p.patrolMaxMinutes = PATROL_MAX_MINUTES.get();
        p.patrolMaxCheckpoints = PATROL_MAX_CHECKPOINTS.get();
        p.serviceBlockMinutes = SERVICE_BLOCK_MINUTES.get();
        p.foodCooldownMinutes = FOOD_COOLDOWN_MINUTES.get();
        p.quizCooldownMinutes = QUIZ_COOLDOWN_MINUTES.get();
        p.resignationCooldownDays = RESIGNATION_COOLDOWN_DAYS.get();
        p.resignationNoticeMinutes = RESIGNATION_NOTICE_MINUTES.get();

        p.missionMinMinutes = MISSION_MIN_MINUTES.get();
        p.missionMaxMinutes = MISSION_MAX_MINUTES.get();
        p.missionMaxScheduleDays = MISSION_MAX_SCHEDULE_DAYS.get();
        p.missionMaxReward = MISSION_MAX_REWARD.get();
        p.missionMaxXpReward = MISSION_MAX_XP_REWARD.get();
        p.missionMaxCopiesPerDraft = MISSION_MAX_COPIES_PER_DRAFT.get();
        p.missionMaxRewardPool = MISSION_MAX_REWARD_POOL.get();
        p.missionMaxRewardPerIssuerPerDay = MISSION_MAX_REWARD_PER_ISSUER_PER_DAY.get();
        p.missionMaxActivePerPlayer = MISSION_MAX_ACTIVE_PER_PLAYER.get();
        p.missionDefaultMinimumRank = MISSION_DEFAULT_MIN_RANK.get();
        p.missionMaxAssignees = MISSION_MAX_ASSIGNEES.get();
        p.missionRetentionLimit = MISSION_RETENTION_LIMIT.get();
        p.missionQuickCreateEnabled = MISSION_QUICK_CREATE_ENABLED.get();
        p.missionQuickCreateLocalOnly = MISSION_QUICK_CREATE_LOCAL_ONLY.get();
        p.missionRewardOverrideMargin = MISSION_REWARD_OVERRIDE_MARGIN.get();

        p.incidentsEnabled = INCIDENTS_ENABLED.get();
        p.incidentCitizenReportCooldownSeconds = INCIDENT_CITIZEN_REPORT_COOLDOWN_SECONDS.get();
        p.incidentMaxActiveCitizenReports = INCIDENT_MAX_ACTIVE_CITIZEN_REPORTS.get();
        p.incidentDefaultExpirationSeconds = INCIDENT_DEFAULT_EXPIRATION_SECONDS.get();
        p.incidentMaxSupportingGuards = INCIDENT_MAX_SUPPORTING_GUARDS.get();
        p.incidentMaxDescriptionLength = INCIDENT_MAX_DESCRIPTION_LENGTH.get();
        p.whistleEnabled = WHISTLE_ENABLED.get();
        p.whistleCooldownSeconds = WHISTLE_COOLDOWN_SECONDS.get();
        p.whistleSoundRadius = WHISTLE_SOUND_RADIUS.get();
        p.bolosEnabled = BOLOS_ENABLED.get();
        p.boloMinimumIssuerRank = BOLO_MINIMUM_ISSUER_RANK.get();
        p.boloCancellationMinimumRank = BOLO_CANCELLATION_MINIMUM_RANK.get();
        p.boloDefaultExpirationSeconds = BOLO_DEFAULT_EXPIRATION_SECONDS.get();
        p.boloMaxReasonLength = BOLO_MAX_REASON_LENGTH.get();
        p.boloMaxActivePerSubject = BOLO_MAX_ACTIVE_PER_SUBJECT.get();
        p.evidenceEnabled = EVIDENCE_ENABLED.get();
        p.searchRangeBlocks = SEARCH_RANGE_BLOCKS.get();
        p.evidenceMaxReasonLength = EVIDENCE_MAX_REASON_LENGTH.get();

        p.autoMarkKills = AUTO_MARK_KILLS.get();
        p.autoMarkWitnessOnly = AUTO_MARK_WITNESS_ONLY.get();
        p.autoBountyEnabled = AUTO_BOUNTY_ENABLED.get();
        p.autoBountyAmount = AUTO_BOUNTY_AMOUNT.get();
        p.autoBountyAfterHours = AUTO_BOUNTY_AFTER_HOURS.get();

        p.friskEnabled = FRISK_ENABLED.get();
        p.friskRange = FRISK_RANGE.get();
        p.friskOfferSeconds = FRISK_OFFER_SECONDS.get();
        p.friskCooldownSeconds = FRISK_COOLDOWN_SECONDS.get();

        p.patrolOfficerEnabled = PATROL_ENABLED.get();
        p.patrolPostRadius = PATROL_POST_RADIUS.get();
        p.patrolScanRange = PATROL_SCAN_RANGE.get();
        p.patrolEngageCooldownSeconds = PATROL_ENGAGE_COOLDOWN_SECONDS.get();
        p.posterEnabled = POSTER_ENABLED.get();
        p.posterHoldRadius = POSTER_HOLD_RADIUS.get();
        p.posterCycleSeconds = POSTER_CYCLE_SECONDS.get();
        p.maskEnabled = MASK_ENABLED.get();
        p.maskRecognitionRadius = MASK_RECOGNITION_RADIUS.get();
        p.maskItemIds = new java.util.LinkedHashSet<>(MASK_ITEM_IDS.get());
        p.surrenderEnabled = SURRENDER_ENABLED.get();
        p.surrenderDiscountPercent = SURRENDER_DISCOUNT_PERCENT.get();
        p.surrenderOfferSeconds = SURRENDER_OFFER_SECONDS.get();
        p.corruptionEnabled = CORRUPTION_ENABLED.get();
        p.corruptionReportCooldownSeconds = CORRUPTION_REPORT_COOLDOWN.get();
        p.corruptionWitnessRadius = CORRUPTION_WITNESS_RADIUS.get();

        p.cuffRequestTimeoutSeconds = CUFF_REQUEST_TIMEOUT_SECONDS.get();
        p.surrenderTimeoutSeconds = SURRENDER_TIMEOUT_SECONDS.get();
        p.cuffSlownessTicks = CUFF_SLOWNESS_TICKS.get();
        p.cuffSlownessAmplifier = CUFF_SLOWNESS_AMPLIFIER.get();
        p.cuffBreakDistance = CUFF_BREAK_DISTANCE.get();
        p.cuffBreakGraceSeconds = CUFF_BREAK_GRACE_SECONDS.get();
        p.cuffActionLock = CUFF_ACTION_LOCK.get();
        p.hideHeldItemWhenPossible = HIDE_HELD_ITEM_WHEN_POSSIBLE.get();
        p.genericKeyTokens = new java.util.ArrayList<>(GENERIC_KEY_TOKENS.get());

        p.ropeSlownessTicks = ROPE_SLOWNESS_TICKS.get();
        p.ropeSlownessAmplifier = ROPE_SLOWNESS_AMPLIFIER.get();
        p.headSackBlindnessTicks = HEAD_SACK_BLINDNESS_TICKS.get();
        p.restraintActionLock = RESTRAINT_ACTION_LOCK.get();

        p.downedEnabled = DOWNED_ENABLED.get();
        p.downedOnlyFromPeople = DOWNED_ONLY_FROM_PEOPLE.get();
        p.downedCooldownSeconds = DOWNED_COOLDOWN_SECONDS.get();
        p.downedSlownessTicks = DOWNED_SLOWNESS_TICKS.get();
        p.downedSlownessAmplifier = DOWNED_SLOWNESS_AMPLIFIER.get();
        p.downedWakeHealthRatio = DOWNED_WAKE_HEALTH_RATIO.get();
        p.downedFreezeInPlace = DOWNED_FREEZE_IN_PLACE.get();
        p.downedActionLock = DOWNED_ACTION_LOCK.get();
        p.downedDurationSeconds = DOWNED_COOLDOWN_SECONDS.get();
        p.downedCooldownSeconds = DOWNED_COOLDOWN_SECONDS.get();

        p.carryTransportDeadlineSeconds = CARRY_TRANSPORT_DEADLINE_SECONDS.get();
        p.resuscitationTimeoutSeconds = RESUSCITATION_TIMEOUT_SECONDS.get();
        p.resuscitationProgressPercent = RESUSCITATION_PROGRESS_PERCENT.get();
        p.unconsciousCustodyDurationSeconds = UNCONSCIOUS_CUSTODY_DURATION_SECONDS.get();
        p.jailDeliveryDeadlineSeconds = JAIL_DELIVERY_DEADLINE_SECONDS.get();
        p.jailAutomaticRevivalEnabled = JAIL_AUTOMATIC_REVIVAL_ENABLED.get();
        p.jailAutomaticRevivalDelaySeconds = JAIL_AUTOMATIC_REVIVAL_DELAY_SECONDS.get();
        p.secondWeaponHitBehavior = SECOND_WEAPON_HIT_BEHAVIOR.get();
        p.ordinaryDamageBehavior = ORDINARY_DAMAGE_BEHAVIOR.get();
        p.nonWeaponDamageBehavior = NON_WEAPON_DAMAGE_BEHAVIOR.get();
        p.exceptionalDamageBehavior = EXCEPTIONAL_DAMAGE_BEHAVIOR.get();
        p.criminalRopeEnabled = CRIMINAL_ROPE_ENABLED.get();
        p.criminalCutterEnabled = CRIMINAL_CUTTER_ENABLED.get();
        p.policeCuffsEnabled = POLICE_CUFFS_ENABLED.get();
        p.universalKeyEnabled = UNIVERSAL_KEY_ENABLED.get();
        p.blackSackApplicationEnabled = BLACK_SACK_APPLICATION_ENABLED.get();
        p.blackSackRemovalEnabled = BLACK_SACK_REMOVAL_ENABLED.get();
        p.blackSackSelfRemoval = BLACK_SACK_SELF_REMOVAL.get();
        p.logoutRecoveryBehavior = LOGOUT_RECOVERY_BEHAVIOR.get();
        p.restartRecoveryBehavior = RESTART_RECOVERY_BEHAVIOR.get();
        p.deathRecoveryBehavior = DEATH_RECOVERY_BEHAVIOR.get();
        p.dimensionChangeRecoveryBehavior = DIMENSION_CHANGE_RECOVERY_BEHAVIOR.get();
        p.missingDestinationRecoveryBehavior = MISSING_DESTINATION_RECOVERY_BEHAVIOR.get();

        p.arrestRewardMinimum = ARREST_REWARD_MIN.get();
        p.arrestRewardMaximum = ARREST_REWARD_MAX.get();
        p.arrestMaxDailyPayout = ARREST_REWARD_MAX_DAILY.get();
        p.arrestMinorDivider = ARREST_MINOR_DIVIDER.get();
        p.arrestAliveMultiplier = ARREST_ALIVE_MULTIPLIER.get();
        p.arrestDeathMultiplier = ARREST_DEATH_MULTIPLIER.get();

        int[] tiers = StrajaPolicies.coinTierValues(COIN_TIER_RATIO.get(),
                COIN_BRASS_VALUE.get(), COIN_SILVER_VALUE.get(), COIN_GOLD_VALUE.get());
        p.coinTierRatio = COIN_TIER_RATIO.get();
        // putIfAbsent: on colliding tier values the lower denomination keeps
        // the slot, so a misconfigured upper tier is unvalued rather than
        // silently re-pricing a lower tier's coin.
        p.coinItemIds = new java.util.LinkedHashMap<>();
        p.coinItemIds.putIfAbsent(tiers[0], coinItem(COIN_BRONZE_ITEM));
        p.coinItemIds.putIfAbsent(tiers[1], coinItem(COIN_BRASS_ITEM));
        p.coinItemIds.putIfAbsent(tiers[2], coinItem(COIN_SILVER_ITEM));
        p.coinItemIds.putIfAbsent(tiers[3], coinItem(COIN_GOLD_ITEM));
        p.laborFreedomPriceMode = LABOR_FREEDOM_MODE.get();
        p.laborFreedomFlatPrice = LABOR_FREEDOM_FLAT_PRICE.get();
        p.laborFreedomFineMultiplier = LABOR_FREEDOM_FINE_MULTIPLIER.get();
        p.bountyEnabled = BOUNTY_ENABLED.get();
        p.bountyMinAmount = BOUNTY_MIN_AMOUNT.get();
        p.bountyMaxAmount = BOUNTY_MAX_AMOUNT.get();
        p.bountyFineMultiplier = BOUNTY_FINE_MULTIPLIER.get();
        p.bountyTtlDays = BOUNTY_TTL_DAYS.get();
        p.bountySurrenderRadius = BOUNTY_SURRENDER_RADIUS.get();
        p.bountySurrenderSeconds = BOUNTY_SURRENDER_SECONDS.get();
        p.bountyTetherRadius = BOUNTY_TETHER_RADIUS.get();
        p.bountyTeleportDistance = BOUNTY_TELEPORT_DISTANCE.get();
        p.bountyBreakGraceSeconds = BOUNTY_BREAK_GRACE_SECONDS.get();
        p.bountyBailWindowHours = BOUNTY_BAIL_WINDOW_HOURS.get();
        p.bountyDefaultCampId = BOUNTY_DEFAULT_CAMP.get();
        p.debtEnabled = DEBT_ENABLED.get();
        p.debtReleaseBlockThreshold = DEBT_RELEASE_BLOCK_THRESHOLD.get();
        p.debtOnBlocked = DEBT_ON_BLOCKED.get().toUpperCase(java.util.Locale.ROOT);
        p.protocolEnabled = PROTOCOL_ENABLED.get();
        p.protocolActorName = PROTOCOL_ACTOR_NAME.get();
        p.inspectionLedgerLimit = INSPECTION_LEDGER_LIMIT.get();

        var watchedItems = StrajaPolicies.parseStringIntMap(STORAGE_WATCHED_ITEMS.get());
        if (!watchedItems.isEmpty()) p.storageWatchedItemUnits = watchedItems;
        p.storageAlliedTeams = new java.util.ArrayList<>(STORAGE_ALLIED_TEAMS.get());
        p.storageExemptPlayers = new java.util.ArrayList<>(STORAGE_EXEMPT_PLAYERS.get());
        p.storageAlliesHandleGoods = STORAGE_ALLIES_HANDLE_GOODS.get();
        p.storageHuntTeam = STORAGE_HUNT_TEAM.get();
        p.storageHuntQuestId = STORAGE_HUNT_QUEST_ID.get();
        p.storageFactionId = STORAGE_FACTION_ID.get();
        p.storageAggroPeriodTicks = STORAGE_AGGRO_PERIOD_TICKS.get();
        p.storageChestPollTicks = STORAGE_CHEST_POLL_TICKS.get();
        p.storageEnforcePeriodTicks = STORAGE_ENFORCE_PERIOD_TICKS.get();
        p.storageSuspectRange = STORAGE_SUSPECT_RANGE.get();
        p.storageAggroRange = STORAGE_AGGRO_RANGE.get();
        p.storageUnarmedGuardsPassive = STORAGE_UNARMED_GUARDS_PASSIVE.get();

        p.salaryPerHour = mapOrDefault(StrajaPolicies.parseIntMap(SALARY_PER_HOUR.get()),
                defaults().salaryPerHour);
        p.salaryPerGrade = mapOrDefault(StrajaPolicies.parseStringIntMap(SALARY_PER_GRADE.get()),
                defaults().salaryPerGrade);
        p.salaryCommissionerPerHour = SALARY_COMMISSIONER_PER_HOUR.get();
        p.salaryGranularitySeconds = SALARY_GRANULARITY_SECONDS.get();
        p.salaryMaxPaidMinutesPerDay = SALARY_MAX_PAID_MINUTES_PER_DAY.get();
        p.salaryWindowMinutes = SALARY_WINDOW_MINUTES.get();
        p.salaryActivityGraceSeconds = SALARY_ACTIVITY_GRACE_SECONDS.get();
        p.dutyAutoEndOfflineMinutes = DUTY_AUTO_END_OFFLINE_MINUTES.get();
        p.salaryActivityMoveThreshold = SALARY_ACTIVITY_MOVE_THRESHOLD.get();
        p.weeklyStipendEnabled = WEEKLY_STIPEND_ENABLED.get();
        p.weeklyStipendAmount = WEEKLY_STIPEND_AMOUNT.get();
        p.weeklyStipendRequiredServiceBlocks = WEEKLY_STIPEND_REQUIRED_SERVICE_BLOCKS.get();
        p.weeklyInactivityDays = WEEKLY_INACTIVITY_DAYS.get();
        p.absenceMaxNoticeDays = ABSENCE_MAX_NOTICE_DAYS.get();
        p.mobilizationPay = MOBILIZATION_PAY.get();
        p.rankNames = mapOrDefault(StrajaPolicies.parseIntStringMap(RANK_NAMES.get()),
                defaults().rankNames);
        p.tradeRankNames = mapOrDefault(StrajaPolicies.parseIntStringMap(TRADE_RANK_NAMES.get()),
                defaults().tradeRankNames);
        p.rankPrefixChat = RANK_PREFIX_CHAT.get();
        p.rankPrefixTab = RANK_PREFIX_TAB.get();
        p.rankPrefixNameplate = RANK_PREFIX_NAMEPLATE.get();
        p.commissionerPrefix = COMMISSIONER_PREFIX.get();
        p.reportIntervalDays = REPORT_INTERVAL_DAYS.get();
        p.reportBlockDutyWhenOverdue = REPORT_BLOCK_DUTY_WHEN_OVERDUE.get();
        p.reportsAutoFileOverdue = REPORT_AUTO_FILE_OVERDUE.get();
        p.audienceNotifyCooldownSeconds = AUDIENCE_NOTIFY_COOLDOWN.get();
        p.promotionServiceBlocks = mapOrDefault(StrajaPolicies.parseIntMap(PROMOTION_SERVICE_BLOCKS.get()),
                defaults().promotionServiceBlocks);
        p.freeDutyMinRank = FREE_DUTY_MIN_RANK.get();
        p.dutyRouteMode = "ROUTE".equalsIgnoreCase(String.valueOf(DUTY_ROUTE_MODE.get()))
                ? "ROUTE" : "FREE_BEAT";
        p.dutyCheckpointGuide = DUTY_CHECKPOINT_GUIDE.get();
        p.dutyResponseMultiplier = DUTY_RESPONSE_MULTIPLIER.get();
        p.dutyResponseCreditMinutes = DUTY_RESPONSE_CREDIT_MINUTES.get();
        p.dispatchPushMinSeverity = "ROUTINE".equalsIgnoreCase(String.valueOf(DISPATCH_PUSH_MIN_SEVERITY.get()))
                ? "ROUTINE" : "URGENT";
        p.dispatchCallTtlMinutes = DISPATCH_CALL_TTL_MINUTES.get();
        p.dispatchMaxPushTargets = DISPATCH_MAX_PUSH_TARGETS.get();
        p.dispatchEnlistedMaxRank = DISPATCH_ENLISTED_MAX_RANK.get();
        p.dispatchRetentionLimit = DISPATCH_RETENTION_LIMIT.get();
        p.secretaryRadiusBlocks = SECRETARY_RADIUS_BLOCKS.get();
        p.captureDutyFaction = CAPTURE_DUTY_FACTION.get();
        p.strajaTeamName = STRAJA_TEAM_NAME.get();
        p.emergencyUrgencyTtlMinutes = EMERGENCY_URGENCY_TTL.get();
        p.emergencyPayMultiplier = EMERGENCY_PAY_MULTIPLIER.get();
        p.emergencyMaxPayMultiplier = EMERGENCY_MAX_PAY_MULTIPLIER.get();
        p.emergencyPatrolRounds = EMERGENCY_PATROL_ROUNDS.get();
        p.emergencyMaxPatrolRounds = EMERGENCY_MAX_PATROL_ROUNDS.get();
        p.quizPassThreshold = QUIZ_PASS_THRESHOLD.get();
        p.quiz = listOrDefault(StrajaPolicies.modernQuiz(StrajaPolicies.parseQuiz(QUIZ_QUESTIONS.get()),
                defaults().quiz, StrajaLanguage::wordings), defaults().quiz);
        p.trainingQuiz = listOrDefault(StrajaPolicies.modernQuiz(
                StrajaPolicies.parseQuiz(TRAINING_QUIZ_QUESTIONS.get()), defaults().trainingQuiz,
                StrajaLanguage::wordings),
                defaults().trainingQuiz);
        p.jailerName = JAILER_NAME.get();
        p.jailerGuardImmunity = JAILER_GUARD_IMMUNITY.get();
        p.jailerAssaultWoundedAmount = JAILER_ASSAULT_WOUNDED.get();
        p.jailerAssaultKilledAmount = JAILER_ASSAULT_KILLED.get();
        p.jailerAssaultSentenceDays = JAILER_ASSAULT_SENTENCE_DAYS.get();
        p.jailerAssaultMissionMaxAssignees = JAILER_ASSAULT_MISSION_MAX_ASSIGNEES.get();
        p.reputationEnabled = REPUTATION_ENABLED.get();
        p.reputationMinScore = REPUTATION_MIN_SCORE.get();
        p.reputationMaxScore = REPUTATION_MAX_SCORE.get();
        p.reputationOrdinaryKillDelta = REPUTATION_ORDINARY_KILL_DELTA.get();
        p.reputationRestrainedKillDelta = REPUTATION_RESTRAINED_KILL_DELTA.get();
        p.reputationKillOnDutyGuardDelta = REPUTATION_KILL_ON_DUTY_GUARD_DELTA.get();
        p.reputationJailerKillDelta = REPUTATION_JAILER_KILL_DELTA.get();
        p.reputationJailerAssaultDelta = REPUTATION_JAILER_ASSAULT_DELTA.get();
        p.reputationGuardExecutionDelta = REPUTATION_GUARD_EXECUTION_DELTA.get();
        p.reputationPrisonEscapeDelta = REPUTATION_PRISON_ESCAPE_DELTA.get();
        p.reputationCustodyEscapeDelta = REPUTATION_CUSTODY_ESCAPE_DELTA.get();
        p.reputationFineRefusalDelta = REPUTATION_FINE_REFUSAL_DELTA.get();
        p.reputationSentenceCompletionDelta = REPUTATION_SENTENCE_COMPLETION_DELTA.get();
        p.reputationPrisonTaskDelta = REPUTATION_PRISON_TASK_DELTA.get();
        p.reputationPrisonTaskCap = REPUTATION_PRISON_TASK_CAP.get();
        p.reputationFinePaymentDelta = REPUTATION_FINE_PAYMENT_DELTA.get();
        p.recruitmentMinReputation = RECRUITMENT_MIN_REPUTATION.get();
        p.lawfulHostilityWindowSeconds = LAWFUL_HOSTILITY_WINDOW_SECONDS.get();
        p.kits = mapOrDefault(StrajaPolicies.parseKits(KITS.get()), defaults().kits);
        p.armoryStock = listOrDefault(StrajaPolicies.parseArmoryItems(ARMORY_STOCK.get()),
                defaults().armoryStock);
        p.armoryReserves = listOrDefault(StrajaPolicies.parseArmoryItems(ARMORY_RESERVES.get()),
                defaults().armoryReserves);
        p.foodItem = FOOD_ITEM.get();
        p.foodAmount = FOOD_AMOUNT.get();
        p.trainingManualItem = TRAINING_MANUAL_ITEM.get();
        p.promotionBonusHours = PROMOTION_BONUS_HOURS.get();
        p.requisitionPointsPerBlock = REQUISITION_POINTS_PER_BLOCK.get();
        p.demotionServiceBlockCost = DEMOTION_SERVICE_BLOCK_COST.get();
        p.suspensionRequisitionCost = SUSPENSION_REQUISITION_COST.get();
        p.requireRealCoinProviderOutsideLocal = REQUIRE_REAL_COIN_PROVIDER_OUTSIDE_LOCAL.get();
        p.requireCommissionerUuidOutsideLocal = REQUIRE_COMMISSIONER_UUID_OUTSIDE_LOCAL.get();
        p.requireDebugDisabledOutsideLocal = REQUIRE_DEBUG_DISABLED_OUTSIDE_LOCAL.get();

        p.identityCardsEnabled = IDENTITY_CARDS_ENABLED.get();
        p.identityCardValidityDays = IDENTITY_CARD_VALIDITY_DAYS.get();
        p.artifactRegistryEnabled = ARTIFACT_REGISTRY_ENABLED.get();
        p.artifactPendingHours = ARTIFACT_PENDING_HOURS.get();
        p.artifactSerialPrefix = ARTIFACT_SERIAL_PREFIX.get();
        p.artifactRegulatedItemIds = new java.util.ArrayList<>(ARTIFACT_REGULATED_ITEMS.get());
        p.forgeryEnabled = FORGERY_ENABLED.get();
        p.forgeryTierWeights = new java.util.ArrayList<>(FORGERY_TIER_WEIGHTS.get());
        p.forgeryAnvilXpLicensed = FORGERY_ANVIL_XP_LICENSED.get();
        p.forgeryAnvilXpUnlicensed = FORGERY_ANVIL_XP_UNLICENSED.get();
        p.forgeryExemplarRequired = FORGERY_EXEMPLAR_REQUIRED.get();
        p.artifactScanAtGates = ARTIFACT_SCAN_AT_GATES.get();

        p.envelopeEnabled = ENVELOPE_ENABLED.get();
        p.envelopeFallbackToChat = ENVELOPE_FALLBACK_TO_CHAT.get();
        p.envelopeMaxBodyLength = ENVELOPE_MAX_BODY_LENGTH.get();

        p.archiveEnabled = ARCHIVE_ENABLED.get();
        p.archiveCommissionerAlways = ARCHIVE_COMMISSIONER_ALWAYS.get();
        p.archiveMaxFoldersPerOwner = ARCHIVE_MAX_FOLDERS_PER_OWNER.get();
        p.archiveMaxSheetsPerFolder = ARCHIVE_MAX_SHEETS_PER_FOLDER.get();
        p.archiveMaxCatalogEntriesPerFolder = ARCHIVE_MAX_CATALOG_PER_FOLDER.get();
        p.archiveMaxTitleLength = ARCHIVE_MAX_TITLE_LENGTH.get();
        p.archiveMaxContentLength = ARCHIVE_MAX_CONTENT_LENGTH.get();
        p.archiveMaxRecipients = ARCHIVE_MAX_RECIPIENTS.get();
        p.archiveMaxCopiesPerOperation = ARCHIVE_MAX_COPIES_PER_OPERATION.get();

        p.roomRetentionLimit = ROOM_RETENTION_LIMIT.get();
        p.roomMaxDimension = ROOM_MAX_DIMENSION.get();
        p.roomMaxBlocks = ROOM_MAX_BLOCKS.get();
        p.roomWaitlistRetentionDays = ROOM_WAITLIST_RETENTION_DAYS.get();
        p.roomMinInteriorX = ROOM_MIN_INTERIOR_X.get();
        p.roomMinInteriorY = ROOM_MIN_INTERIOR_Y.get();
        p.roomMinInteriorZ = ROOM_MIN_INTERIOR_Z.get();
        p.roomRequireSingleDoor = ROOM_REQUIRE_SINGLE_DOOR.get();
        p.roomAllowedAccessBlocks = new java.util.ArrayList<>(ROOM_ALLOWED_ACCESS_BLOCKS.get());

        p.finesEnabled = FINES_ENABLED.get();
        p.appealsEnabled = APPEALS_ENABLED.get();
        p.fineOnlineDaysUntilEscalation = FINE_ONLINE_DAYS_UNTIL_ESCALATION.get();
        p.minecraftDayMinutes = FINE_MINECRAFT_DAY_MINUTES.get();
        p.fineMaxLawLength = FINE_MAX_LAW_LENGTH.get();
        p.fineMaxDescriptionLength = FINE_MAX_DESCRIPTION_LENGTH.get();
        p.finePaymentRequiresReception = FINE_PAYMENT_REQUIRES_RECEPTION.get();
        p.appealDecisionTimeoutRealDays = APPEAL_DECISION_TIMEOUT_REAL_DAYS.get();
        p.appealMaxReasonLength = APPEAL_MAX_REASON_LENGTH.get();
        p.appealMaxPerWindow = APPEAL_MAX_PER_WINDOW.get();
        p.appealAbuseWindowRealDays = APPEAL_ABUSE_WINDOW_DAYS.get();
        p.appealAbuseBlockRealDays = APPEAL_ABUSE_BLOCK_DAYS.get();
        p.escalationMissionMinutes = FINE_ESCALATION_MISSION_MINUTES.get();
        p.fineAllowedAmounts = new java.util.ArrayList<>(FINE_ALLOWED_AMOUNTS.get());
        p.sentenceDaysByAmount = mapOrDefault(StrajaPolicies.parseIntMap(SENTENCE_DAYS_BY_AMOUNT.get()),
                defaults().sentenceDaysByAmount);

        p.prisonEnabled = PRISON_ENABLED.get();
        p.prisonMaxCells = PRISON_MAX_CELLS.get();
        p.prisonActiveMinutesPerMinecraftDay = PRISON_ACTIVE_MINUTES_PER_DAY.get();
        p.prisonDefaultSentenceDays = PRISON_DEFAULT_SENTENCE_DAYS.get();
        p.prisonAfkGraceSeconds = PRISON_AFK_GRACE_SECONDS.get();
        p.prisonMaxSentenceDays = PRISON_MAX_SENTENCE_DAYS.get();
        p.prisonArrestRadius = PRISON_ARREST_RADIUS.get();
        p.prisonRetentionLimit = PRISON_RETENTION_LIMIT.get();
        p.cellTamperSeconds = CELL_TAMPER_SECONDS.get();
        p.cellTamperQuickSeconds = CELL_TAMPER_QUICK_SECONDS.get();
        p.cellTamperRange = CELL_TAMPER_RANGE.get();
        p.cellBrokenMinutes = CELL_BROKEN_MINUTES.get();
        p.manhuntGuardDetectRadius = MANHUNT_GUARD_DETECT_RADIUS.get();
        p.manhuntMinutes = MANHUNT_MINUTES.get();
        p.manhuntHintSeconds = MANHUNT_HINT_SECONDS.get();
        p.manhuntHintBaseRadius = MANHUNT_HINT_BASE_RADIUS.get();
        p.manhuntHintGrowthPerMinute = MANHUNT_HINT_GROWTH_PER_MINUTE.get();
        p.manhuntRecapturePenaltyDays = MANHUNT_RECAPTURE_PENALTY_DAYS.get();
        p.escapeDigClicks = ESCAPE_DIG_CLICKS.get();
        p.escapeDigCooldownMs = ESCAPE_DIG_COOLDOWN_MS.get();
        p.escapeTunnelBlocks = new ArrayList<>(ESCAPE_TUNNEL_BLOCKS.get());
        p.cellPickSeconds = CELL_PICK_SECONDS.get();
        p.cellPickJamPercent = CELL_PICK_JAM_PERCENT.get();
        p.cellJammedMinutes = CELL_JAMMED_MINUTES.get();
        p.cellPickOpenMinutes = CELL_PICK_OPEN_MINUTES.get();
        p.bribePostPrice = BRIBE_POST_PRICE.get();
        p.bribeRadius = BRIBE_RADIUS.get();
        p.bribeDoorOpenSeconds = BRIBE_DOOR_OPEN_SECONDS.get();
        p.bribeOfferMs = BRIBE_OFFER_MS.get();
        p.npcBribeAcceptPercent = BRIBE_NPC_ACCEPT_PERCENT.get();
        p.blendGraceSeconds = BLEND_GRACE_SECONDS.get();
        p.contrabandItems = new ArrayList<>(CONTRABAND_ITEMS.get());
        p.tunnelFoundPenaltyMinutes = TUNNEL_FOUND_PENALTY_MINUTES.get();
        p.inspectionRadius = INSPECTION_RADIUS.get();
        p.escapeRetentionLimit = ESCAPE_RETENTION_LIMIT.get();
        p.jobDefs = new ArrayList<>(JOB_DEFS.get());
        p.tradeOfferMs = TRADE_OFFER_MS.get();
        p.standingTunnelPenalty = STANDING_TUNNEL_PENALTY.get();
        p.standingJamPenalty = STANDING_JAM_PENALTY.get();
        p.inspectionCallIntervalMinutes = INSPECTION_CALL_INTERVAL_MINUTES.get();
        p.jobRetentionLimit = JOB_RETENTION_LIMIT.get();
        p.paroleMinStanding = PAROLE_MIN_STANDING.get();
        p.paroleMinServedPercent = PAROLE_MIN_SERVED_PERCENT.get();
        p.paroleCleanHours = PAROLE_CLEAN_HOURS.get();
        p.paroleObjectionMinutes = PAROLE_OBJECTION_MINUTES.get();
        p.paroleRefusalCooldownHours = PAROLE_REFUSAL_COOLDOWN_HOURS.get();
        p.paroleLengthHours = PAROLE_LENGTH_HOURS.get();
        p.paroleCheckInHours = PAROLE_CHECK_IN_HOURS.get();
        p.paroleBailAmount = PAROLE_BAIL_AMOUNT.get();
        p.paroleConditionalHours = PAROLE_CONDITIONAL_HOURS.get();
        p.transferRideEnabled = TRANSFER_RIDE_ENABLED.get();
        p.transferMinRideBlocks = TRANSFER_MIN_RIDE_BLOCKS.get();
        p.transferEscortWaitMinutes = TRANSFER_ESCORT_WAIT_MINUTES.get();
        p.transferMaxEscorts = TRANSFER_MAX_ESCORTS.get();
        p.transferWalkBlocksPerHour = TRANSFER_WALK_BLOCKS_PER_HOUR.get();
        p.transferRiskMultiplier = TRANSFER_RISK_MULTIPLIER.get();
        p.escortTetherRadius = ESCORT_TETHER_RADIUS.get();
        p.escortGateBypassRadius = ESCORT_GATE_BYPASS_RADIUS.get();
        p.escortTeleportDistance = ESCORT_TELEPORT_DISTANCE.get();
        p.lockerChestsPerPrisoner = LOCKER_CHESTS_PER_PRISONER.get();

        p.auditEnabled = AUDIT_ENABLED.get();
        p.auditRetentionLimit = AUDIT_RETENTION_LIMIT.get();

        p.complaintsEnabled = COMPLAINTS_ENABLED.get();
        p.complaintMaxDescriptionLength = COMPLAINT_MAX_DESCRIPTION_LENGTH.get();
        p.complaintMaxEvidenceLength = COMPLAINT_MAX_EVIDENCE_LENGTH.get();
        p.complaintMaxActivePerComplainant = COMPLAINT_MAX_ACTIVE_PER_COMPLAINANT.get();
        p.complaintMaxParticipants = COMPLAINT_MAX_PARTICIPANTS.get();
        p.complaintDefaultSeverity = COMPLAINT_DEFAULT_SEVERITY.get();
        p.complaintMaxReward = COMPLAINT_MAX_REWARD.get();
        p.complaintMaxRewardPerReviewerPerDay = COMPLAINT_MAX_REWARD_PER_REVIEWER_PER_DAY.get();
        p.complaintSlaMillis = COMPLAINT_SLA_DAYS.get() * 24L * 60 * 60 * 1000;
        p.complaintRewardBySeverity = mapOrDefault(
                StrajaPolicies.parseIntMap(COMPLAINT_REWARD_BY_SEVERITY.get()),
                defaults().complaintRewardBySeverity);

        p.debugEnabled = DEBUG_ENABLED.get();
        p.debugLocalOnly = DEBUG_LOCAL_ONLY.get();
        p.debugRevealQuizAnswers = DEBUG_REVEAL_QUIZ_ANSWERS.get();
        p.debugAllowGrantRank = DEBUG_ALLOW_GRANT_RANK.get();
        p.debugAllowCommissionerOverride = DEBUG_ALLOW_COMMISSIONER_OVERRIDE.get();
        p.testCommandsEnabled = TEST_COMMANDS_ENABLED.get();

        p.commandAdminLevel = COMMAND_ADMIN_LEVEL.get();
        p.commandSetupLevel = COMMAND_SETUP_LEVEL.get();
        p.quizEnabled = QUIZ_ENABLED.get();
        p.manhuntEnabled = MANHUNT_ENABLED.get();
        p.manhuntRetentionLimit = MANHUNT_RETENTION_LIMIT.get();
        p.transferRetentionLimit = TRANSFER_RETENTION_LIMIT.get();
        p.paroleEnabled = PAROLE_ENABLED.get();
        p.escapeDisguiseEnabled = ESCAPE_DISGUISE_ENABLED.get();
        p.escapeBribesEnabled = ESCAPE_BRIBES_ENABLED.get();
        p.escapeLockBreakingEnabled = ESCAPE_LOCK_BREAKING_ENABLED.get();
        p.escapeDiggingEnabled = ESCAPE_DIGGING_ENABLED.get();
        p.jobsTradeEnabled = JOBS_TRADE_ENABLED.get();
        p.jobsEnabled = JOBS_ENABLED.get();
        p.dispatchEnabled = DISPATCH_ENABLED.get();
        p.reportsEnabled = REPORTS_ENABLED.get();
        p.audiencesEnabled = AUDIENCES_ENABLED.get();
        p.delegationEnabled = DELEGATION_ENABLED.get();
        p.delegationSweepSeconds = DELEGATION_SWEEP_SECONDS.get();
        p.delegationTimeoutHours = DELEGATION_TIMEOUT_HOURS.get();
        p.armyEnabled = ARMY_ENABLED.get();
        p.armyAutoIntervalMinutes = ARMY_AUTO_INTERVAL_MINUTES.get();
        p.armyMusterDelayMinutes = ARMY_MUSTER_DELAY_MINUTES.get();
        p.armyActiveWindowMinutes = ARMY_ACTIVE_WINDOW_MINUTES.get();
        p.whipDamage = WHIP_DAMAGE.get();
        p.whipKnockback = WHIP_KNOCKBACK.get();
        p.nestedContainerDepth = NESTED_CONTAINER_DEPTH.get();
        p.documentInspectRadius = DOCUMENT_INSPECT_RADIUS.get();
        p.witnessRadius = WITNESS_RADIUS.get();
        p.bountyMinPosterRank = BOUNTY_MIN_POSTER_RANK.get();
        p.patrolCuffRange = PATROL_CUFF_RANGE.get();
        p.patrolMeleeRange = PATROL_MELEE_RANGE.get();
        p.patrolMeleeStopHealth = PATROL_MELEE_STOP_HEALTH.get();
        p.missionBoardPostingDays = BOARD_POSTING_DAYS.get();
        p.missionBoardReach = BOARD_REACH.get();
        p.resuscitationDistance = RESUSCITATION_DISTANCE.get();
        p.gradeNames = mapOrDefault(StrajaPolicies.parseStringMap(GRADE_NAMES.get()),
                defaults().gradeNames);
        p.mapTexts(Tr::data);
        return p;
    }

    /** The configured coin, or Straja's own when no installed mod provides it. */
    private static String coinItem(ForgeConfigSpec.ConfigValue<String> tier) {
        String configured = tier.get();
        ResourceLocation id = ResourceLocation.tryParse(configured);
        if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)) return configured;
        org.slf4j.LoggerFactory.getLogger("Straja").warn(
                com.dwurdy.straja.domain.model.Text.STRAJA_PREFIX + "Coin item '{}' does not exist; using {}",
                configured, tier.getDefault());
        return tier.getDefault();
    }

    /** Built-in defaults used as fallback when a configured list parses to nothing. */
    private static StrajaPolicies defaults() {
        return new StrajaPolicies();
    }

    /** Keeps the parsed map unless it is empty (cleared or fully malformed input). */
    private static <K, V> java.util.Map<K, V> mapOrDefault(
            java.util.Map<K, V> parsed, java.util.Map<K, V> fallback) {
        return parsed.isEmpty() ? fallback : parsed;
    }

    private static <T> java.util.List<T> listOrDefault(java.util.List<T> parsed, java.util.List<T> fallback) {
        return parsed.isEmpty() ? fallback : parsed;
    }

    private static boolean isItemId(Object o) {
        return o instanceof String s && ResourceLocation.tryParse(s) != null;
    }

    private static boolean isNonBlankString(Object o) {
        return o instanceof String s && !s.isBlank();
    }

    /** Authentic serials must never share the FRG- shadow-record namespace. */
    private static boolean isSafeSerialPrefix(Object o) {
        return o instanceof String s && !s.isBlank()
                && !s.trim().toUpperCase(java.util.Locale.ROOT).startsWith("FRG-");
    }

    private static boolean isNpcProviderMode(Object o) {
        return o instanceof String s
                && ("customnpcs".equalsIgnoreCase(s.trim())
                        || "desk-menu".equalsIgnoreCase(s.trim())
                        || "debug-text".equalsIgnoreCase(s.trim()));
    }

    private static boolean isFreedomPriceMode(Object o) {
        return o instanceof String s
                && ("flat".equalsIgnoreCase(s.trim()) || "fines_multiplier".equalsIgnoreCase(s.trim()));
    }

    private static boolean isDebtOnBlocked(Object o) {
        return o instanceof String s
                && ("CAMP".equalsIgnoreCase(s.trim()) || "CELL".equalsIgnoreCase(s.trim()));
    }

    private static boolean isDamageBehavior(Object o) {
        return o instanceof String s && java.util.Arrays.stream(
                com.dwurdy.straja.domain.model.DamageBehavior.values())
                .anyMatch(value -> value.name().equalsIgnoreCase(s.trim()));
    }

    private static boolean isRecoveryBehavior(Object o) {
        return o instanceof String s && java.util.Arrays.stream(
                com.dwurdy.straja.domain.model.RecoveryBehavior.values())
                .anyMatch(value -> value.name().equalsIgnoreCase(s.trim()));
    }

    private static boolean isIntMapEntry(Object o) {
        if (!(o instanceof String s)) return false;
        int sep = s.indexOf('=');
        if (sep <= 0) return false;
        try {
            Integer.parseInt(s.substring(0, sep).trim());
            Integer.parseInt(s.substring(sep + 1).trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isStringIntEntry(Object o) {
        if (!(o instanceof String s)) return false;
        int sep = s.indexOf('=');
        if (sep <= 0 || s.substring(0, sep).isBlank()) return false;
        try {
            Integer.parseInt(s.substring(sep + 1).trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isIntStringMapEntry(Object o) {
        if (!(o instanceof String s)) return false;
        int sep = s.indexOf('=');
        if (sep <= 0 || sep == s.length() - 1) return false;
        try {
            Integer.parseInt(s.substring(0, sep).trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isGradeNameEntry(Object o) {
        if (!(o instanceof String s)) return false;
        int sep = s.indexOf('=');
        return sep > 0 && !s.substring(sep + 1).isBlank() && java.util.Arrays.stream(
                com.dwurdy.straja.domain.model.CareerGrade.values())
                .anyMatch(grade -> grade.name().equals(s.substring(0, sep).trim()));
    }

    private static boolean isKitEntry(Object o) {
        if (!(o instanceof String s)) return false;
        int sep = s.indexOf('=');
        return sep > 0 && ResourceLocation.tryParse(
                s.substring(sep + 1).split(",")[0].trim()) != null;
    }

    private static boolean isArmoryEntry(Object o) {
        if (!(o instanceof String s)) return false;
        String[] parts = s.split("\\|", 5);
        return parts.length >= 5 && ResourceLocation.tryParse(parts[1].trim()) != null;
    }

    private static boolean isQuizEntry(Object o) {
        return o instanceof String s && s.split("\\|", 4).length >= 4;
    }
}
