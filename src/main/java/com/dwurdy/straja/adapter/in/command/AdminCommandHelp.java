package com.dwurdy.straja.adapter.in.command;

import static com.dwurdy.straja.adapter.in.StrajaText.refusal;

import com.dwurdy.straja.domain.model.Tr;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Structured administrator help for the /straja command tree.
 *
 * <p>The command tree is the source of truth for available syntax. Help nodes
 * are attached after registration so every literal and argument node gets the
 * same {@code help} suffix without duplicating command builders.</p>
 */
final class AdminCommandHelp {
    static final int ADMIN_PERMISSION = CommandPermissions.ADMIN;
    static final int SETUP_PERMISSION = CommandPermissions.SETUP;

    record RootEntry(String syntax, String description, int permission, String section) {
        /** The command as the permission list names it; the first one where a line shows several. */
        String command() {
            String words = syntax.substring("/straja ".length());
            return words.startsWith("checkpoint add") ? "checkpoint add" : words.split("[ |]", 2)[0];
        }
    }

    private static final List<RootEntry> ROOT_ENTRIES = List.of(
            new RootEntry("/straja status", Tr.n("Shows your Straja status and rank."), 0, Tr.n("INFORMATION")),
            new RootEntry("/straja rules", Tr.n("Shows the operating rules."), 0, Tr.n("INFORMATION")),
            new RootEntry("/straja stop", Tr.n("Ends your shift when the rules for your rank allow it."), 0, Tr.n("INFORMATION")),
            new RootEntry("/straja help", Tr.n("Shows the player guide, or this index for admins."), 0, Tr.n("INFORMATION")),
            new RootEntry("/straja backup", Tr.n("Creates a size-limited, persistent snapshot of the Straja data."), ADMIN_PERMISSION, Tr.n("ADMIN: OP 3")),
            new RootEntry("/straja personnel ...", Tr.n("Inspects the personnel records held by the server."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja promotion ...", Tr.n("Manages promotion requests and their evidence."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja document ...", Tr.n("Inspects documents and instruments."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja equipment ledger <player>", Tr.n("Inspects equipment obligations."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja mobilization ...", Tr.n("Inspects and ends mobilizations."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja campaign ...", Tr.n("Inspects, starts and ends campaigns."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja unit ...", Tr.n("Inspects military units and schedules operations."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja settlement list|show|review|retry|void|reconcile ...", Tr.n("Inspects and recovers settlements."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja station status|validate", Tr.n("Checks stations and the jurisdiction fallback."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3/4")),
            new RootEntry("/straja doctor consistency", Tr.n("Runs consistency diagnostics without repairing anything by default."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry("/straja outbox status|pending|retry|dead-letter", Tr.n("Inspects and recovers outbound events without exposing secrets."), ADMIN_PERMISSION, Tr.n("STAFF AND RECORDS: OP 3")),
            new RootEntry(Tr.n("/straja invite <player>"), Tr.n("Invites a player into the recruitment process."), ADMIN_PERMISSION, Tr.n("RECRUITMENT AND PERSONNEL: OP 3")),
            new RootEntry("/straja recruit", Tr.n("Starts recruitment for the player running the command."), ADMIN_PERMISSION, Tr.n("RECRUITMENT AND PERSONNEL: OP 3")),
            new RootEntry(Tr.n("/straja quiz [answer]"), Tr.n("Shows or checks the admission quiz."), ADMIN_PERMISSION, Tr.n("RECRUITMENT AND PERSONNEL: OP 3")),
            new RootEntry(Tr.n("/straja promote|demote|suspend|fire <player>"), Tr.n("Manages a member's rank and standing."), ADMIN_PERMISSION, Tr.n("RECRUITMENT AND PERSONNEL: OP 3")),
            new RootEntry(Tr.n("/straja reinstate <player>"), Tr.n("Brings back a suspended or dismissed member."), ADMIN_PERMISSION, Tr.n("RECRUITMENT AND PERSONNEL: OP 3")),
            new RootEntry("/straja faction|specialization ...", Tr.n("Manages a member's affiliation and specializations."), ADMIN_PERMISSION, Tr.n("RECRUITMENT AND PERSONNEL: OP 3")),

            new RootEntry("/straja start", Tr.n("Starts a shift for the player running the command."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry("/straja checkpoint <id>", Tr.n("Activates the given checkpoint on the current route."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry(Tr.n("/straja special <start|resume|complete> <player>"), Tr.n("Manages a player's special duty."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry("/straja resign", Tr.n("Records a resignation and the choice to hand in equipment."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry("/straja rejoin", Tr.n("Resumes the return-to-Straja process."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry("/straja salary | coins | food | kit", Tr.n("Shows or grants the player's operational resources."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry("/straja merit [dock ...]", Tr.n("Shows the merit ledger or applies an authorized deduction."), ADMIN_PERMISSION, Tr.n("DUTY AND EQUIPMENT: OP 3")),

            new RootEntry("/straja report|message|request <text>", Tr.n("Sends a report, a message or a request to the inbox."), ADMIN_PERMISSION, Tr.n("COMMUNICATION: OP 3")),
            new RootEntry("/straja payroll ...", Tr.n("Sets wages by pay rank, runs payday and shows who is owed money."), 2, Tr.n("DUTY AND EQUIPMENT: OP 3")),
            new RootEntry("/straja letter ...", Tr.n("Sends letters and items straight to players, even offline ones."), ADMIN_PERMISSION, Tr.n("COMMUNICATION: OP 3")),
            new RootEntry("/straja inbox", Tr.n("Reads the admin inbox; the service makes the final access check."), ADMIN_PERMISSION, Tr.n("COMMUNICATION: OP 3")),
            new RootEntry("/straja mission ...", Tr.n("Manages missions, carnets, invitations and templates."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja cuffs ...", Tr.n("Manages restraint requests and states."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja prison ...", Tr.n("Manages cells, arrests and releases."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja desk ...", Tr.n("Manages merchant desks and the sales ledger."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja fine ...", Tr.n("Manages fines, appeals, tasks and warrants."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja complaint ...", Tr.n("Manages complaints and investigations."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja room ...", Tr.n("Manages rooms and who lives in them."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),
            new RootEntry("/straja archive ...", Tr.n("Works with folders, sheets, ledgers and signed documents."), ADMIN_PERMISSION, Tr.n("ARCHIVE: OP 3")),
            new RootEntry("/straja identity ...", Tr.n("Lists, issues, revokes or marks ID cards under control."), ADMIN_PERMISSION, Tr.n("IDENTITY: OP 3")),
            new RootEntry("/straja inspector ...", Tr.n("Manages Inspector licenses; register is open to licensed inspectors."), ADMIN_PERMISSION, Tr.n("IDENTITY: OP 3")),
            new RootEntry("/straja transporter ...", Tr.n("Manages Transporter licenses; seal|unseal are open to licensed transporters."), ADMIN_PERMISSION, Tr.n("IDENTITY: OP 3")),
            new RootEntry("/straja artifact ...", Tr.n("Checks or revokes serial marks in the central registry."), ADMIN_PERMISSION, Tr.n("IDENTITY: OP 3")),
            new RootEntry("/straja book give [player]", Tr.n("Issues the daily patrol guide (spotting forgeries)."), ADMIN_PERMISSION, Tr.n("IDENTITY: OP 3")),
            new RootEntry("/straja emergency ...", Tr.n("Starts or ends the emergency procedure; the service keeps final authority."), ADMIN_PERMISSION, Tr.n("OPERATIONS: OP 3")),

            new RootEntry("/straja checkpoint add|remove ...", Tr.n("Edits the persistent list of checkpoints."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja set-checkpoint <id>", Tr.n("Saves the given checkpoint at your current position."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry(Tr.n("/straja set-mission-time <id> <minutes>"), Tr.n("Sets the default duration of a mission."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry(Tr.n("/straja set-location <name>"), Tr.n("Saves the position and dimension of a Straja location."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja setup ...", Tr.n("Shows the checklist or applies the guided headquarters setup."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja config ...", Tr.n("Shows and changes every setting, and applies ready-made setups."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja policy ...", Tr.n("Reads or edits the persistent policy overrides."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja commissioner ...", Tr.n("Manages who the Commissioner is; the selection is saved in the config."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja migrate <worldPath>", Tr.n("Imports old KubeJS data into the native stores."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja npc ...", Tr.n("Manages the Straja NPC registry and entities."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja debug ...", Tr.n("Runs local diagnostics; the environment policy still applies."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4")),
            new RootEntry("/straja test ...", Tr.n("Runs the virtual test surface, only where the local environment allows it."), SETUP_PERMISSION, Tr.n("SETUP AND OPERATION: OP 4"))
    );

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("personnel", Tr.n("Inspects the persistent personnel registry.")),
            Map.entry("personnel list", Tr.n("Lists the personnel records.")),
            Map.entry("personnel show", Tr.n("Shows a player's persistent personnel state.")),
            Map.entry("personnel profession", Tr.n("Assigns a profession through the authorized personnel flow.")),
            Map.entry("personnel appoint", Tr.n("Creates an appointment with an explicit station and jurisdiction.")),
            Map.entry("promotion", Tr.n("Manages persistent promotion requests.")),
            Map.entry("document", Tr.n("Manages documents and instruments held by the server.")),
            Map.entry("equipment", Tr.n("Inspects equipment obligations.")),
            Map.entry("mobilization", Tr.n("Manages professional mobilizations.")),
            Map.entry("campaign", Tr.n("Manages campaigns and quotas.")),
            Map.entry("unit", Tr.n("Inspects military units, schedules and cancels operations.")),
            Map.entry("settlement", Tr.n("Inspects settlements and payment state.")),
            Map.entry("settlement retry", Tr.n("Requeues a settlement and tries to pay it.")),
            Map.entry("settlement void", Tr.n("Voids an unpaid settlement.")),
            Map.entry("settlement reconcile", Tr.n("Moves interrupted payments back to the retryable state.")),
            Map.entry("station", Tr.n("Manages stations and their fallback.")),
            Map.entry("station status", Tr.n("Shows the resolved HQ station.")),
            Map.entry("station validate", Tr.n("Checks references and fallback cycles.")),
            Map.entry("doctor", Tr.n("Runs read-only checks on the registries.")),
            Map.entry("doctor consistency", Tr.n("Detects broken references, invalid quantities and duplicate operations.")),
            Map.entry("outbox", Tr.n("Inspects the persistent outbound notification queue.")),
            Map.entry("outbox status", Tr.n("Shows outbound notifications not sent yet.")),
            Map.entry("outbox pending", Tr.n("Lists outbound events waiting for delivery.")),
            Map.entry("outbox retry", Tr.n("Puts an outbound event back in the retry queue.")),
            Map.entry("outbox dead-letter", Tr.n("Lists exhausted outbound events.")),
            Map.entry("invite", Tr.n("Invites the target player into recruitment.")),
            Map.entry("recruit", Tr.n("Applies for recruitment as the player running the command.")),
            Map.entry("recrute", Tr.n("Romanian name of /straja recruit.")),
            Map.entry("quiz", Tr.n("Shows the questions or checks the answer you sent.")),
            Map.entry("start", Tr.n("Starts a shift for the player running the command.")),
            Map.entry("stop", Tr.n("Ends the shift and enforces the return-to-Secretary rule.")),
            Map.entry("special", Tr.n("Manages the special duty cycle for a player.")),
            Map.entry("special start", Tr.n("Starts special duty.")),
            Map.entry("special resume", Tr.n("Resumes interrupted special duty.")),
            Map.entry("special complete", Tr.n("Completes special duty.")),
            Map.entry("resign", Tr.n("Records the resignation.")),
            Map.entry("demisie", Tr.n("Romanian name of /straja resign.")),
            Map.entry("rejoin", Tr.n("Starts the return to Straja.")),
            Map.entry("salary", Tr.n("Shows salary and payment state.")),
            Map.entry("coins", Tr.n("Shows the coin balance.")),
            Map.entry("food", Tr.n("Shows or grants the operational ration.")),
            Map.entry("kit", Tr.n("Shows or grants the operational kit.")),
            Map.entry("merit", Tr.n("Shows the merit ledger.")),
            Map.entry("merit dock", Tr.n("Deducts merit from a player.")),
            Map.entry("promote", Tr.n("Promotes a member after the service checks the rules.")),
            Map.entry("demote", Tr.n("Demotes a member after the service checks the rules.")),
            Map.entry("suspend", Tr.n("Suspends a member.")),
            Map.entry("fire", Tr.n("Dismisses a member.")),
            Map.entry("reinstate", Tr.n("Returns a member to the roster.")),
            Map.entry("faction", Tr.n("Sets a member's native faction.")),
            Map.entry("specialization", Tr.n("Manages a member's specializations.")),
            Map.entry("specialization add", Tr.n("Adds a specialization.")),
            Map.entry("specialization remove", Tr.n("Removes a specialization.")),
            Map.entry("report", Tr.n("Sends a report to the inbox.")),
            Map.entry("message", Tr.n("Sends a message to the inbox.")),
            Map.entry("request", Tr.n("Sends a request to the inbox.")),
            Map.entry("inbox", Tr.n("Reads the latest admin messages.")),
            Map.entry("mission", Tr.n("Shows the mission list when no subcommand is given.")),
            Map.entry("mission list", Tr.n("Lists available or relevant missions.")),
            Map.entry("mission carnet", Tr.n("Gives the player a mission carnet.")),
            Map.entry("mission create", Tr.n("Creates a mission directly for a player.")),
            Map.entry("mission draft", Tr.n("Manages the mission draft in the carnet.")),
            Map.entry("mission templates", Tr.n("Lists the available templates.")),
            Map.entry("mission template", Tr.n("Manages mission templates.")),
            Map.entry("mission give", Tr.n("Gives a carnet to a target player.")),
            Map.entry("mission invite", Tr.n("Invites a player to a mission.")),
            Map.entry("mission resend", Tr.n("Resends a mission package.")),
            Map.entry("cuffs", Tr.n("Shows the player's restraint state.")),
            Map.entry("cuffs status", Tr.n("Shows the cuffs state.")),
            Map.entry("cuffs downed", Tr.n("Shows the downed state.")),
            Map.entry("cuffs item", Tr.n("Gives the handcuffs item.")),
            Map.entry("cuffs request", Tr.n("Sends or processes a cuff request.")),
            Map.entry("cuffs surrender", Tr.n("Processes a surrender to authority.")),
            Map.entry("cuffs release", Tr.n("Frees the target player from restraints.")),
            Map.entry("cuffs emergency", Tr.n("Forces an emergency release, if the service allows it.")),
            Map.entry("cuffs sack-remove", Tr.n("Removes the head sack.")),
            Map.entry("prison", Tr.n("Shows the prison state.")),
            Map.entry("prison status", Tr.n("Shows the state of detentions.")),
            Map.entry("prison cells", Tr.n("Lists the known cells.")),
            Map.entry("prison arrest", Tr.n("Jails a player for the given number of days.")),
            Map.entry("prison release", Tr.n("Releases a player.")),
            Map.entry("prison cell", Tr.n("Manages cell geometry.")),
            Map.entry("desk", Tr.n("Manages merchant desks; selling is open to players.")),
            Map.entry("desk create", Tr.n("Creates a desk tied to an NPC (name or UUID).")),
            Map.entry("desk add-chest", Tr.n("Arms the picker: right-click chests in the order they should fill.")),
            Map.entry("desk set-price", Tr.n("Sets the unit price in base coins; 0 removes the item.")),
            Map.entry("desk labor", Tr.n("Toggles crediting the work account for prisoners.")),
            Map.entry("desk quartermaster", Tr.n("Sets the desk up as a camp quartermaster from the gate's bans.")),
            Map.entry("desk ledger", Tr.n("Shows the desk's sales ledger, optionally filtered.")),
            Map.entry("desk sell", Tr.n("Sells the goods you carry at the given desk.")),
            Map.entry("camp", Tr.n("Manages labor camps; status is open to prisoners.")),
            Map.entry("camp register", Tr.n("Registers a camp with the given bounds (minX,minY,minZ maxX,maxY,maxZ).")),
            Map.entry("camp link-desk", Tr.n("Links the quartermaster desk to the camp.")),
            Map.entry("camp link-exit", Tr.n("Links the exit checkpoint that turns prisoners back.")),
            Map.entry("camp set-freedom-price", Tr.n("Price of freedom: flat '1g 32s' or a fine multiplier.")),
            Map.entry("camp spawn", Tr.n("Sets the intake/release/dormitory spawn at your position.")),
            Map.entry("camp transfer", Tr.n("Transfers a prisoner from a cell into camp custody.")),
            Map.entry("camp status", Tr.n("Shows work credit and the freedom target.")),
            Map.entry("fine", Tr.n("Opens the fine register.")),
            Map.entry("fine book", Tr.n("Gives the fine book.")),
            Map.entry("fine write", Tr.n("Writes a fine draft.")),
            Map.entry("fine draft", Tr.n("Shows the current fine draft.")),
            Map.entry("fine issue", Tr.n("Issues the fine from the draft.")),
            Map.entry("fine pay", Tr.n("Pays a fine.")),
            Map.entry("fine appeal", Tr.n("Files an appeal against a fine.")),
            Map.entry("fine appeals", Tr.n("Lists the appeals.")),
            Map.entry("fine review", Tr.n("Reviews an appeal.")),
            Map.entry("fine recover", Tr.n("Recovers or retries the payment.")),
            Map.entry("fine list", Tr.n("Lists the fines.")),
            Map.entry("fine tasks", Tr.n("Lists the payment tasks.")),
            Map.entry("fine accept", Tr.n("Accepts a task.")),
            Map.entry("fine complete", Tr.n("Completes a task.")),
            Map.entry("fine refuse", Tr.n("Refuses a task.")),
            Map.entry("fine arrest", Tr.n("Processes the arrest tied to a task.")),
            Map.entry("fine warrant", Tr.n("Issues a hearing warrant.")),
            Map.entry("fine cancel", Tr.n("Cancels a fine.")),
            Map.entry("complaint", Tr.n("Manages complaints and investigations.")),
            Map.entry("room", Tr.n("Shows and manages the Straja rooms.")),
            Map.entry("room status", Tr.n("Shows the state of the rooms.")),
            Map.entry("room list", Tr.n("Lists the rooms.")),
            Map.entry("room create", Tr.n("Creates a room.")),
            Map.entry("room assign", Tr.n("Assigns a player to a room.")),
            Map.entry("room release", Tr.n("Frees a room.")),
            Map.entry("archive", Tr.n("Works with archive folders and documents.")),
            Map.entry("archive role", Tr.n("Sets a player's archivist role.")),
            Map.entry("archive list", Tr.n("Lists the folders.")),
            Map.entry("archive folder", Tr.n("Manages the folders.")),
            Map.entry("archive folder create", Tr.n("Creates a new folder.")),
            Map.entry("archive folder read", Tr.n("Reads a folder.")),
            Map.entry("archive folder close", Tr.n("Closes a folder.")),
            Map.entry("archive folder open", Tr.n("Reopens a folder.")),
            Map.entry("archive sheet", Tr.n("Manages the sheets and documents in a folder.")),
            Map.entry("archive sheet new", Tr.n("Creates a new sheet.")),
            Map.entry("archive sheet edit", Tr.n("Edits the content of a sheet.")),
            Map.entry("archive sheet recipients", Tr.n("Sets the recipients of a sheet.")),
            Map.entry("archive sheet submit", Tr.n("Submits the sheet for processing.")),
            Map.entry("archive sheet read", Tr.n("Reads a sheet.")),
            Map.entry("archive sheet list", Tr.n("Lists the sheets in a folder.")),
            Map.entry("archive sheet sign", Tr.n("Signs a sheet, optionally with a reason.")),
            Map.entry("archive sheet revoke", Tr.n("Revokes a signature or a sheet.")),
            Map.entry("archive sheet copy", Tr.n("Copies a sheet to recipients.")),
            Map.entry("archive sheet pack", Tr.n("Packs a sheet into an envelope.")),
            Map.entry("archive catalog", Tr.n("Manages catalog aliases.")),
            Map.entry("identity", Tr.n("Manages Straja ID cards.")),
            Map.entry("identity list", Tr.n("Lists the registered ID cards.")),
            Map.entry("identity issue", Tr.n("Issues a genuine ID card for a player.")),
            Map.entry("identity forge", Tr.n("Issues a controlled forgery of an ID card, with a subtle tell.")),
            Map.entry("identity revoke", Tr.n("Revokes an ID card by its identifier.")),
            Map.entry("inspector", Tr.n("Manages Inspector licenses.")),
            Map.entry("inspector grant", Tr.n("Grants a player the Inspector license.")),
            Map.entry("inspector revoke", Tr.n("Revokes a player's Inspector license.")),
            Map.entry("inspector list", Tr.n("Lists the active licenses in the registry.")),
            Map.entry("inspector status", Tr.n("Shows your active licenses.")),
            Map.entry("inspector register", Tr.n("Registers and marks the item in your hand; requires an Inspector license.")),
            Map.entry("transporter", Tr.n("Manages Transporter licenses.")),
            Map.entry("transporter grant", Tr.n("Grants a player the Transporter license.")),
            Map.entry("transporter revoke", Tr.n("Revokes a player's Transporter license.")),
            Map.entry("transporter list", Tr.n("Lists the active licenses in the registry.")),
            Map.entry("transporter status", Tr.n("Shows your active licenses.")),
            Map.entry("transporter seal", Tr.n("Seals the military crate in your hand; requires a Transporter license.")),
            Map.entry("transporter unseal", Tr.n("Breaks the seal of your own crate; the authorities can unseal anything.")),
            Map.entry("artifact", Tr.n("Checks or revokes serial marks in the central registry.")),
            Map.entry("artifact check", Tr.n("Shows what the registry really says about a serial mark.")),
            Map.entry("artifact revoke", Tr.n("Revokes a serial mark by its identifier.")),
            Map.entry("license", Tr.n("Shows the Straja licenses you hold.")),
            Map.entry("book", Tr.n("Issues the daily patrol guide with current examples of forgeries.")),
            Map.entry("book give", Tr.n("Hands over the daily patrol guide; the same edition is never issued twice.")),
            Map.entry("emergency", Tr.n("Manages the operational state of emergency.")),
            Map.entry("emergency alert", Tr.n("Publishes an emergency alert.")),
            Map.entry("emergency clear", Tr.n("Clears the active alert.")),
            Map.entry("emergency start", Tr.n("Starts the emergency cycle.")),
            Map.entry("emergency end", Tr.n("Ends the emergency cycle.")),
            Map.entry("emergency status", Tr.n("Shows the state of emergency.")),
            Map.entry("checkpoint", Tr.n("Shows or uses checkpoints; setup changes require OP 4.")),
            Map.entry("checkpoint add", Tr.n("Adds a checkpoint to the setup.")),
            Map.entry("checkpoint remove", Tr.n("Removes a checkpoint from the setup.")),
            Map.entry("set-checkpoint", Tr.n("Saves the current checkpoint under the given identifier.")),
            Map.entry("set-mission-time", Tr.n("Changes the time configured for a mission.")),
            Map.entry("set-location", Tr.n("Saves the current location under the given name.")),
            Map.entry("setup", Tr.n("Shows the checklist and the guided setup actions.")),
            Map.entry("setup commissioner", Tr.n("Appoints the Commissioner in game; the mandate is saved, no restart needed.")),
            Map.entry("setup here", Tr.n("Sets the headquarters locations at your current position.")),
            Map.entry("setup patrol", Tr.n("Sets up the first patrol.")),
            Map.entry("setup npcs", Tr.n("Spawns the missing NPCs at their configured locations.")),
            Map.entry("setup tools", Tr.n("Gives the admin tool kit.")),
            Map.entry("config", Tr.n("Shows and changes every setting of the server.")),
            Map.entry("config list", Tr.n("Lists the sections, or the settings of one section.")),
            Map.entry("config changed", Tr.n("Lists the settings that differ from the default.")),
            Map.entry("config search", Tr.n("Finds settings by a word in their name or explanation.")),
            Map.entry("config get", Tr.n("Shows a setting and explains it.")),
            Map.entry("config set", Tr.n("Changes a setting, saves it and applies it.")),
            Map.entry("config reset", Tr.n("Returns a setting to its default.")),
            Map.entry("config add", Tr.n("Adds an entry to a list setting.")),
            Map.entry("config remove", Tr.n("Removes an entry from a list setting.")),
            Map.entry("config preset", Tr.n("Shows, applies and saves ready-made setups.")),
            Map.entry("policy", Tr.n("Manages policy overrides.")),
            Map.entry("policy list", Tr.n("Lists the available policies.")),
            Map.entry("policy get", Tr.n("Reads a policy.")),
            Map.entry("policy set", Tr.n("Sets a persistent policy.")),
            Map.entry("policy reset", Tr.n("Clears a policy override.")),
            Map.entry("commissioner", Tr.n("Manages who the Commissioner is.")),
            Map.entry("commissioner status", Tr.n("Shows the configured Commissioner and the state of the pin.")),
            Map.entry("commissioner select", Tr.n("Makes an online player the Commissioner and saves the UUID in the config.")),
            Map.entry("migrate", Tr.n("Imports a legacy world into the native stores.")),
            Map.entry("npc", Tr.n("Manages the NPCs and their registry.")),
            Map.entry("npc list", Tr.n("Lists the registered NPCs.")),
            Map.entry("npc spawn", Tr.n("Spawns an NPC at the given position.")),
            Map.entry("npc assign", Tr.n("Assigns a role to an NPC.")),
            Map.entry("npc set-name", Tr.n("Changes an NPC's name.")),
            Map.entry("npc set-skin", Tr.n("Changes an NPC's skin.")),
            Map.entry("npc remove", Tr.n("Removes an NPC from the registry and the world.")),
            Map.entry("npc expertise", Tr.n("Sets the inspector's expertise: junior, veteran or expert.")),
            Map.entry("debug", Tr.n("Runs local diagnostics gated by policy.")),
            Map.entry("test", Tr.n("Runs scenarios with virtual players in the local environment."))
    );

    private static final Map<String, HelpSpec> STRUCTURED_SPECS = Map.ofEntries(
            Map.entry("personnel", new HelpSpec("/straja personnel ...", CommandPermissions.ADMIN,
                    Tr.n("AUTHORIZE_PERSONNEL / personnel management; appointing the Commissioner is separate"),
                    Tr.n("The personnel registry"), Tr.n("Writes personnel records and the matching audit entries"),
                    List.of("personnel", "audit"), List.of("DENIED_APPOINTMENT", "DENIED_STALE_STATE"),
                    List.of("/straja personnel list", "/straja personnel show <player>"),
                    "/straja doctor personnel", true, Tr.n("STAFF AND RECORDS: OP 3"))),
            Map.entry("promotion", new HelpSpec("/straja promotion ...", CommandPermissions.ADMIN,
                    Tr.n("APPROVE_PROMOTION; independent approval required"),
                    Tr.n("Promotion petitions"), Tr.n("Writes the promotion and the career change"),
                    List.of("promotions", "personnel", "audit"), List.of("DENIED_SELF_APPROVAL", "DENIED_STALE_STATE"),
                    List.of("/straja promotion list", "/straja promotion approve <id>"),
                    "/straja promotion show <id>", true, Tr.n("STAFF AND RECORDS: OP 3"))),
            Map.entry("document", new HelpSpec("/straja document ...", CommandPermissions.ADMIN,
                    Tr.n("ISSUE_DOCUMENT; issuer and station are validated on the server"),
                    Tr.n("Documents, instruments and reprints"), Tr.n("Consumes an instrument only once; keeps the evidence"),
                    List.of("documents", "operations", "audit"), List.of("DENIED_AUTHORIZATION", "OPERATION_PAYLOAD_MISMATCH"),
                    List.of("/straja document list", "/straja document reprint <id> <key>"),
                    "/straja doctor operations", true, Tr.n("STAFF AND RECORDS: OP 3"))),
            Map.entry("equipment", new HelpSpec("/straja equipment ...", CommandPermissions.ADMIN,
                    Tr.n("ISSUE_DOCUMENT to issue; WAIVE_EQUIPMENT_DEBT for waivers"),
                    Tr.n("Line-by-line registry of equipment and debts"), Tr.n("Writes issue, delivery, return and hand-over evidence"),
                    List.of("equipment", "documents", "operations"), List.of("DELIVERY_EXCEEDS_REQUEST", "DENIED_AUTHORIZATION"),
                    List.of("/straja equipment ledger <player>", "/straja equipment return <player> <item> <qty>"),
                    "/straja doctor equipment", true, Tr.n("STAFF AND RECORDS: OP 3"))),
            Map.entry("mobilization", new HelpSpec("/straja mobilization ...", CommandPermissions.ADMIN,
                    Tr.n("MOBILIZE_SPECIALISTS and an active scope for professional operations"),
                    Tr.n("Mobilization orders for specialists"), Tr.n("Muster/end/cancel and settlement are idempotent"),
                    List.of("mobilizations", "settlements", "audit"), List.of("DENIED_MOBILIZATION_REQUIRED", "INVALID_STATE"),
                    List.of("/straja mobilization list", "/straja mobilization end <id>"),
                    "/straja settlement show <id>", true, Tr.n("STAFF AND RECORDS: OP 3"))),
            Map.entry("settlement", new HelpSpec("/straja settlement ...", CommandPermissions.ADMIN,
                    Tr.n("Admin access; payouts only go through CurrencyProvider"),
                    Tr.n("Entitlements and exactly-once payments"), Tr.n("The IN_PROGRESS state is saved before each payout"),
                    List.of("settlements", "audit"), List.of("FAILED_RETRYABLE", "REVIEW", "VOID"),
                    List.of("/straja settlement retry <id>", "/straja settlement reconcile"),
                    "/straja settlement show <id>", true, Tr.n("STAFF AND RECORDS: OP 3"))),
            Map.entry("outbox", new HelpSpec("/straja outbox ...", CommandPermissions.ADMIN,
                    Tr.n("Event allowlist and redacted payload"),
                    Tr.n("Persistent queue of outbound notifications"), Tr.n("Sends asynchronously; retry and dead-letter hold no secrets"),
                    List.of("outbox"), List.of("RETRY", "DEAD_LETTER"),
                    List.of("/straja outbox status", "/straja outbox test"),
                    "/straja outbox retry <id>", true, Tr.n("STAFF AND RECORDS: OP 3/4")))
    );

    private AdminCommandHelp() {}

    static void attach(CommandDispatcher<CommandSourceStack> dispatcher) {
        CommandNode<CommandSourceStack> root = dispatcher.getRoot().getChild("straja");
        if (root != null) attach(root, List.of("/straja"), "");
    }

    private static void attach(CommandNode<CommandSourceStack> node,
                               List<String> displayPath,
                               String commandKey) {
        if (!"help".equals(node.getName()) && node.getChild("help") == null) {
            String path = String.join(" ", displayPath);
            var help = Commands.literal("help")
                    .executes(ctx -> show(ctx, node, path, commandKey));
            // Root help is the player recovery surface — parseable at
            // permission 0; subtree help stays admin-only at the parse gate.
            if (!commandKey.isEmpty()) {
                help.requires(CommandAccess::isStaff);
            }
            node.addChild(help.build());
        }

        for (CommandNode<CommandSourceStack> child : new ArrayList<>(node.getChildren())) {
            if ("help".equals(child.getName()) || "npc-action".equals(child.getName())) continue;
            String displaySegment = child instanceof ArgumentCommandNode<?, ?>
                    ? child.getUsageText() : child.getName();
            String nextKey = child instanceof ArgumentCommandNode<?, ?>
                    ? commandKey : append(commandKey, child.getName());
            attach(child, append(displayPath, displaySegment), nextKey);
        }
    }

    private static String append(String base, String value) {
        return base.isEmpty() ? value : base + " " + value;
    }

    private static List<String> append(List<String> base, String value) {
        List<String> result = new ArrayList<>(base);
        result.add(value);
        return result;
    }

    private static int show(CommandContext<CommandSourceStack> ctx,
                            CommandNode<CommandSourceStack> node,
                            String displayPath,
                            String commandKey) {
        CommandSourceStack source = ctx.getSource();
        if (commandKey.isEmpty()) {
            return sendRoot(source);
        }
        if (!CommandAccess.isStaff(source)) {
            source.sendFailure(refusal("straja.cmd.help_op", "straja.remedy.ask_commissioner"));
            return 0;
        }

        int permission = permissionLevel(commandKey);
        if (!CommandAccess.may(source, commandKey)) {
            source.sendFailure(refusal("straja.cmd.command_op", "straja.remedy.ask_commissioner", permission));
            return 0;
        }
        HelpSpec spec = STRUCTURED_SPECS.get(commandKey);
        if (spec == null) {
            send(source, List.of(
                    Tr.t("§lStraja help: %s", displayPath),
                    Tr.t("Description: %s", description(commandKey)),
                    Tr.t("Access: %s", accessLabel(permission))
            ));
        } else {
            List<String> metadata = new ArrayList<>(List.of(
                    Tr.t("§lStraja help: %s", displayPath),
                    Tr.t("Purpose: %s", Tr.t(spec.purpose())),
                    Tr.t("Access: %s", accessLabel(spec.permissionLevel())),
                    Tr.t("Authority: %s", Tr.t(spec.domainAuthorization())),
                    Tr.t("Effects: %s", Tr.t(spec.sideEffects())),
                    Tr.t("Persists: %s", String.join(", ", spec.persistentRecords())),
                    Tr.t("Errors: %s", String.join(", ", spec.errorCodes()))
            ));
            if (!spec.recoveryCommand().isBlank()) metadata.add(Tr.t("Recovery: %s", spec.recoveryCommand()));
            metadata.add(Tr.t("Sensitive: %s", (spec.sensitive() ? Tr.t("yes") : Tr.t("no"))));
            send(source, metadata);
        }

        List<String> children = new ArrayList<>();
        for (CommandNode<CommandSourceStack> child : node.getChildren()) {
            if ("help".equals(child.getName())) continue;
            String childDisplay = child instanceof ArgumentCommandNode<?, ?>
                    ? child.getUsageText() : child.getName();
            String childKey = child instanceof ArgumentCommandNode<?, ?>
                    ? commandKey : append(commandKey, child.getName());
            if (!CommandAccess.may(source, childKey)) continue;
            String syntax = displayPath + " " + childDisplay;
            children.add("  " + syntax + " — " + description(childKey));
        }
        if (!children.isEmpty()) {
            send(source, List.of(Tr.t("Subcommands:")));
            send(source, children);
        }
        if (node.getChild("help") != null) {
            send(source, List.of(Tr.t("Details: %s help", displayPath)));
        }
        return 1;
    }

    private static void send(CommandSourceStack source, List<String> lines) {
        for (String line : lines) source.sendSystemMessage(Component.literal(line));
    }

    /** Bare /straja, and /straja help entry point for every audience. */
    static int showRoot(CommandContext<CommandSourceStack> ctx) {
        return sendRoot(ctx.getSource());
    }

    private static int sendRoot(CommandSourceStack source) {
        if (CommandAccess.isStaff(source)) {
            var lines = rootHelpLines(entry -> CommandAccess.may(source, entry.command()));
            if (CommandAccess.adminLevel() != ADMIN_PERMISSION || CommandAccess.setupLevel() != SETUP_PERMISSION) {
                lines.add("");
                lines.add(Tr.t("On this server, OP 3 above means level %s and OP 4 means level %s.",
                        CommandAccess.adminLevel(), CommandAccess.setupLevel()));
            }
            send(source, lines);
            return 1;
        }
        for (Component line : playerHelp()) source.sendSystemMessage(line);
        return 1;
    }

    static List<String> rootHelpLines(java.util.function.Predicate<RootEntry> visible) {
        List<String> lines = new ArrayList<>();
        lines.add(Tr.t("§lStraja: admin help"));
        lines.add(Tr.t("Details: /straja <command> help"));
        lines.add(Tr.t("Help is available from OP 3; setup requires OP 4."));
        String section = "";
        for (RootEntry entry : ROOT_ENTRIES) {
            if (!visible.test(entry)) continue;
            if (!entry.section().equals(section)) {
                section = entry.section();
                lines.add("");
                lines.add("§l" + Tr.t(section));
            }
            lines.add(Tr.t(entry.syntax()) + " — " + Tr.t(entry.description()));
        }
        return lines;
    }

    private static List<Component> playerHelp() {
        List<Component> lines = new ArrayList<>(List.of(
                Component.translatable("straja.help.player.intro"),
                Component.translatable("straja.help.player.first_step")));
        for (var entry : StrajaCommands.CommandPolicy.playerHelpEntries()) {
            lines.add(Component.literal(entry.command())
                    .withStyle(style -> style
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, entry.command()))
                            .withUnderlined(true))
                    .append(Component.literal(" — "))
                    .append(Component.translatable(entry.descKey())));
        }
        lines.add(Component.translatable("straja.help.player.faq"));
        return lines;
    }

    static int permissionLevel(String command) {
        return CommandPermissions.permissionLevel(command);
    }

    static String description(String command) {
        String known = DESCRIPTIONS.get(command);
        if (known != null) return Tr.t(known);
        if (command == null || command.isBlank()) return Tr.t("Index of the Straja commands.");
        String last = command.substring(command.lastIndexOf(' ') + 1);
        if (last.startsWith("<")) return Tr.t("Fills in the %s parameter.", last);
        if (!command.contains(" ")) return Tr.t("Runs \"%s\".", last);
        return Tr.t("Runs the \"%s\" operation of the %s flow.", last,
                command.substring(0, command.lastIndexOf(' ')));
    }

    private static String accessLabel(int permission) {
        return permission == 0 ? "public"
                : "OP " + CommandAccess.configured(permission);
    }
}
