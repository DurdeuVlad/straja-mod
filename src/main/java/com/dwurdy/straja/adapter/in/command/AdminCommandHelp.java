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

    private record RootEntry(String syntax, String description, int permission, String section) {}

    private static final List<RootEntry> ROOT_ENTRIES = List.of(
            new RootEntry("/straja status", Tr.n("Afișează starea și rangul tău Straja."), 0, Tr.n("INFORMARE")),
            new RootEntry("/straja rules | regulament", Tr.n("Afișează regulamentul operațional."), 0, Tr.n("INFORMARE")),
            new RootEntry("/straja stop", Tr.n("Încheie serviciul când regulile rangului permit asta."), 0, Tr.n("INFORMARE")),
            new RootEntry("/straja help | ajutor", Tr.n("Afișează orientarea (jucători) sau acest index "
                    + "(admini)."), 0, Tr.n("INFORMARE")),
            new RootEntry("/straja backup", Tr.n("Creează un snapshot persistent și bounded al datelor "
                    + "Straja."), ADMIN_PERMISSION, "ADMIN — OP 3"),
            new RootEntry("/straja personnel ...", Tr.n("Inspectează personalul V2 server-authoritative."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja promotion ...", Tr.n("Gestionează cereri și dovezi de promovare V2."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja document ...", Tr.n("Inspectează documente și instrumente V2."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja equipment ledger <player>", Tr.n("Inspectează obligațiile de echipament "
                    + "V2."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja mobilization ...", Tr.n("Inspectează și încheie mobilizări V2."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja campaign ...", Tr.n("Inspectează, pornește și încheie campanii V2."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja unit ...", Tr.n("Inspectează unitățile militare și programează operații."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja settlement list|show|review|retry|void|reconcile ...", Tr.n("Inspectează și "
                    + "recuperează decontări V2."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja station status|validate", Tr.n("Verifică stațiile și fallback-ul "
                    + "jurisdicțional."), ADMIN_PERMISSION, "V2 — OP 3/4"),
            new RootEntry("/straja doctor consistency", Tr.n("Rulează diagnosticele de consistență fără "
                    + "reparații implicite."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry("/straja outbox status|pending|retry|dead-letter", Tr.n("Inspectează și "
                    + "recuperează evenimente outbound fără a expune secrete."), ADMIN_PERMISSION, "V2 — OP 3"),
            new RootEntry(Tr.n("/straja invite <jucător>"), Tr.n("Invită un jucător în procesul de "
                    + "recrutare."), ADMIN_PERMISSION, Tr.n("RECRUTARE ȘI PERSONAL — OP 3")),
            new RootEntry("/straja recruit | recrute", Tr.n("Pornește recrutarea pentru jucătorul executor."), ADMIN_PERMISSION, Tr.n("RECRUTARE ȘI PERSONAL — "
                    + "OP 3")),
            new RootEntry(Tr.n("/straja quiz [răspuns]"), Tr.n("Afișează sau validează chestionarul de "
                    + "admitere."), ADMIN_PERMISSION, Tr.n("RECRUTARE ȘI PERSONAL — OP 3")),
            new RootEntry(Tr.n("/straja promote|demote|suspend|fire <jucător>"), Tr.n("Administrează rangul și "
                    + "statutul unui membru."), ADMIN_PERMISSION, Tr.n("RECRUTARE ȘI PERSONAL — OP 3")),
            new RootEntry(Tr.n("/straja reinstate <jucător>"), Tr.n("Reintroduce un membru suspendat sau "
                    + "concediat."), ADMIN_PERMISSION, Tr.n("RECRUTARE ȘI PERSONAL — OP 3")),
            new RootEntry("/straja faction|specialization ...", Tr.n("Administrează afilierea și "
                    + "specializările unui membru."), ADMIN_PERMISSION, Tr.n("RECRUTARE ȘI PERSONAL — OP 3")),

            new RootEntry("/straja start", Tr.n("Pornește serviciul pentru jucătorul executor."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — "
                    + "OP 3")),
            new RootEntry("/straja checkpoint <id>", Tr.n("Activează checkpoint-ul indicat pe traseul "
                    + "curent."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — OP 3")),
            new RootEntry(Tr.n("/straja special <start|resume|complete> <jucător>"), Tr.n("Gestionează serviciul "
                    + "special al unui jucător."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — OP 3")),
            new RootEntry("/straja resign | demisie", Tr.n("Înregistrează demisia și opțiunea de predare a "
                    + "echipamentului."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — OP 3")),
            new RootEntry("/straja rejoin", Tr.n("Reia procesul de revenire în Straja."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — "
                    + "OP 3")),
            new RootEntry("/straja salary | coins | food | kit", Tr.n("Afișează sau acordă resursele "
                    + "operaționale ale jucătorului."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — OP 3")),
            new RootEntry("/straja merit [dock ...]", Tr.n("Afișează registrul de merit sau aplică o "
                    + "deducere autorizată."), ADMIN_PERMISSION, Tr.n("SERVICIU ȘI ECHIPARE — OP 3")),

            new RootEntry("/straja report|message|request <text>", Tr.n("Trimite o sesizare, un mesaj sau "
                    + "o cerere în inbox."), ADMIN_PERMISSION, Tr.n("COMUNICARE — OP 3")),
            new RootEntry("/straja payroll ...", Tr.n("Stabilește salarii pe ranguri, plătește leafa și "
                    + "arată cine are de primit."), 2, Tr.n("SERVICIU ȘI ECHIPARE — OP 3")),
            new RootEntry("/straja letter ...", Tr.n("Trimite scrisori și obiecte direct jucătorilor, și celor "
                    + "deconectați."), ADMIN_PERMISSION, Tr.n("COMUNICARE — OP 3")),
            new RootEntry("/straja inbox", Tr.n("Citește inbox-ul administrativ; accesul final este "
                    + "verificat de serviciu."), ADMIN_PERMISSION, Tr.n("COMUNICARE — OP 3")),
            new RootEntry("/straja mission ...", Tr.n("Gestionează misiuni, carnete, invitații și șabloane."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja cuffs ...", Tr.n("Gestionează cereri și stări de contenție."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja prison ...", Tr.n("Gestionează celule, arestări și eliberări."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja desk ...", Tr.n("Gestionează birourile de negustor și registrul de "
                    + "vânzări."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja fine ...", Tr.n("Gestionează amenzi, apeluri, sarcini și mandate."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja complaint ...", Tr.n("Gestionează plângeri și investigații."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja room ...", Tr.n("Gestionează camerele și repartizarea lor."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),
            new RootEntry("/straja archive ...", Tr.n("Lucrează cu dosare, file, registre și documente "
                    + "semnate."), ADMIN_PERMISSION, Tr.n("ARHIVĂ — OP 3")),
            new RootEntry("/straja identity ...", Tr.n("Listează, emite, revocă sau marchează controlat "
                    + "legitimații."), ADMIN_PERMISSION, Tr.n("IDENTITATE — OP 3")),
            new RootEntry("/straja inspector ...", Tr.n("Administrează licențele de Inspector; register "
                    + "este deschis inspectorilor licențiați."), ADMIN_PERMISSION, Tr.n("IDENTITATE — OP 3")),
            new RootEntry("/straja transporter ...", Tr.n("Administrează licențele de Transportator; "
                    + "seal|unseal sunt deschise transportatorilor licențiați."), ADMIN_PERMISSION, Tr.n("IDENTITATE — OP 3")),
            new RootEntry("/straja artifact ...", Tr.n("Verifică sau revocă marcile de serie din registrul "
                    + "central."), ADMIN_PERMISSION, Tr.n("IDENTITATE — OP 3")),
            new RootEntry("/straja book give [player]", Tr.n("Emite ghidul de patrulare al zilei "
                    + "(detectarea falsurilor)."), ADMIN_PERMISSION, Tr.n("IDENTITATE — OP 3")),
            new RootEntry("/straja emergency ...", Tr.n("Pornește sau închide procedura de urgență; "
                    + "autoritatea finală rămâne în serviciu."), ADMIN_PERMISSION, Tr.n("OPERAȚIUNI — OP 3")),

            new RootEntry("/straja checkpoint add|remove ...", Tr.n("Modifică lista persistentă de "
                    + "checkpoint-uri."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja set-checkpoint <id>", Tr.n("Salvează checkpoint-ul indicat la poziția "
                    + "curentă."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry(Tr.n("/straja set-mission-time <id> <minute>"), Tr.n("Setează durata implicită a unei "
                    + "misiuni."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry(Tr.n("/straja set-location <nume>"), Tr.n("Salvează poziția și dimensiunea pentru o "
                    + "locație Straja."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja setup ...", Tr.n("Arată checklist-ul sau aplică setup-ul ghidat al "
                    + "sediului."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja policy ...", Tr.n("Citește sau modifică override-urile de politici "
                    + "persistente."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja commissioner ...", Tr.n("Gestionează identitatea Comisarului — selecția "
                    + "persistă în config."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja migrate <worldPath>", Tr.n("Importă datele vechi KubeJS în store-urile "
                    + "native."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja npc ...", Tr.n("Administrează registrul și entitățile NPC Straja."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja debug ...", Tr.n("Rulează diagnostice locale; politica mediului rămâne "
                    + "obligatorie."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4")),
            new RootEntry("/straja test ...", Tr.n("Rulează suprafața de test virtuală, doar în mediul "
                    + "local permis."), SETUP_PERMISSION, Tr.n("SETUP ȘI OPERARE — OP 4"))
    );

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("personnel", Tr.n("Inspectează registrul persistent de personal V2.")),
            Map.entry("personnel list", Tr.n("Listează înregistrările de personal V2.")),
            Map.entry("personnel show", Tr.n("Arată starea persistentă V2 a unui jucător.")),
            Map.entry("personnel profession", Tr.n("Atribuie o profesie V2 prin fluxul de personal "
                    + "autorizat.")),
            Map.entry("personnel appoint", Tr.n("Creează o numire V2 cu stație și jurisdicție explicită.")),
            Map.entry("promotion", Tr.n("Gestionează cereri persistente de promovare V2.")),
            Map.entry("document", Tr.n("Gestionează documente și instrumente server-authoritative.")),
            Map.entry("equipment", Tr.n("Inspectează obligațiile de echipament V2.")),
            Map.entry("mobilization", Tr.n("Gestionează mobilizările profesionale V2.")),
            Map.entry("campaign", Tr.n("Gestionează campanii și cote V2.")),
            Map.entry("unit", Tr.n("Inspectează unitățile militare, programează și anulează operații.")),
            Map.entry("settlement", Tr.n("Inspectează decontările V2 și starea plăților.")),
            Map.entry("settlement retry", Tr.n("Reintroduce și încearcă plata unei decontări.")),
            Map.entry("settlement void", Tr.n("Anulează o decontare neplătită.")),
            Map.entry("settlement reconcile", Tr.n("Mută plățile întrerupte în starea retryable.")),
            Map.entry("station", Tr.n("Gestionează stațiile și fallback-ul lor.")),
            Map.entry("station status", Tr.n("Arată stația HQ rezolvată.")),
            Map.entry("station validate", Tr.n("Verifică referințele și ciclurile de fallback.")),
            Map.entry("doctor", Tr.n("Rulează verificări read-only ale registrelor V2.")),
            Map.entry("doctor consistency", Tr.n("Detectează referințe rupte, cantități invalide și "
                    + "operații duplicate.")),
            Map.entry("outbox", Tr.n("Inspectează coada persistentă de notificări outbound.")),
            Map.entry("outbox status", Tr.n("Arată notificările outbound încă nesent.")),
            Map.entry("outbox pending", Tr.n("Listează evenimentele outbound care așteaptă livrarea.")),
            Map.entry("outbox retry", Tr.n("Reintroduce un eveniment outbound în coada de retry.")),
            Map.entry("outbox dead-letter", Tr.n("Listează evenimentele outbound epuizate.")),
            Map.entry("invite", Tr.n("Invită jucătorul țintă în fluxul de recrutare.")),
            Map.entry("recruit", Tr.n("Aplică recrutarea pentru jucătorul executor.")),
            Map.entry("recrute", Tr.n("Alias românesc pentru recruit.")),
            Map.entry("quiz", Tr.n("Afișează întrebările sau verifică răspunsul trimis.")),
            Map.entry("start", Tr.n("Pornește serviciul pentru jucătorul executor.")),
            Map.entry("stop", Tr.n("Încheie serviciul și respectă regula de revenire la Secretariat.")),
            Map.entry("special", Tr.n("Gestionează ciclul serviciului special pentru un jucător.")),
            Map.entry("special start", Tr.n("Pornește serviciul special.")),
            Map.entry("special resume", Tr.n("Reia serviciul special întrerupt.")),
            Map.entry("special complete", Tr.n("Finalizează serviciul special.")),
            Map.entry("resign", Tr.n("Înregistrează demisia.")),
            Map.entry("demisie", Tr.n("Alias românesc pentru resign.")),
            Map.entry("rejoin", Tr.n("Pornește revenirea în Straja.")),
            Map.entry("salary", Tr.n("Afișează salariul și starea plăților.")),
            Map.entry("coins", Tr.n("Afișează soldul de monede.")),
            Map.entry("food", Tr.n("Afișează sau acordă rația operațională.")),
            Map.entry("kit", Tr.n("Afișează sau acordă kit-ul operațional.")),
            Map.entry("merit", Tr.n("Afișează registrul de merit.")),
            Map.entry("merit dock", Tr.n("Aplică o deducere de merit unui jucător.")),
            Map.entry("promote", Tr.n("Promovează un membru, după verificarea regulilor din serviciu.")),
            Map.entry("demote", Tr.n("Retrogradează un membru, după verificarea regulilor din serviciu.")),
            Map.entry("suspend", Tr.n("Suspendă un membru.")),
            Map.entry("fire", Tr.n("Concediază un membru.")),
            Map.entry("reinstate", Tr.n("Reintroduce un membru în efectiv.")),
            Map.entry("faction", Tr.n("Setează facțiunea nativă a unui membru.")),
            Map.entry("specialization", Tr.n("Administrează specializările unui membru.")),
            Map.entry("specialization add", Tr.n("Adaugă o specializare.")),
            Map.entry("specialization remove", Tr.n("Elimină o specializare.")),
            Map.entry("report", Tr.n("Trimite o sesizare în inbox.")),
            Map.entry("message", Tr.n("Trimite un mesaj în inbox.")),
            Map.entry("request", Tr.n("Trimite o cerere în inbox.")),
            Map.entry("inbox", Tr.n("Citește ultimele mesaje administrative.")),
            Map.entry("mission", Tr.n("Arată lista de misiuni când nu este indicată o subcomandă.")),
            Map.entry("mission list", Tr.n("Listează misiunile disponibile sau relevante.")),
            Map.entry("mission carnet", Tr.n("Oferă carnetul de misiuni jucătorului.")),
            Map.entry("mission create", Tr.n("Creează o misiune direct pentru un jucător.")),
            Map.entry("mission draft", Tr.n("Gestionează draftul de misiune din carnet.")),
            Map.entry("mission templates", Tr.n("Listează șabloanele disponibile.")),
            Map.entry("mission template", Tr.n("Administrează șabloanele de misiuni.")),
            Map.entry("mission give", Tr.n("Oferă carnetul unui jucător țintă.")),
            Map.entry("mission invite", Tr.n("Invită un jucător într-o misiune.")),
            Map.entry("mission resend", Tr.n("Retrimite pachetul unei misiuni.")),
            Map.entry("cuffs", Tr.n("Arată starea de contenție a jucătorului.")),
            Map.entry("cuffs status", Tr.n("Arată starea cătușelor.")),
            Map.entry("cuffs downed", Tr.n("Arată starea downed.")),
            Map.entry("cuffs item", Tr.n("Oferă obiectul de cătușe.")),
            Map.entry("cuffs request", Tr.n("Trimite sau procesează o cerere de cătușe.")),
            Map.entry("cuffs surrender", Tr.n("Procesează o predare către autoritate.")),
            Map.entry("cuffs release", Tr.n("Eliberează jucătorul țintă din contenție.")),
            Map.entry("cuffs emergency", Tr.n("Forțează eliberarea de urgență, dacă serviciul permite.")),
            Map.entry("cuffs sack-remove", Tr.n("Îndepărtează sacul de pe cap.")),
            Map.entry("prison", Tr.n("Arată starea închisorii.")),
            Map.entry("prison status", Tr.n("Arată starea detențiilor.")),
            Map.entry("prison cells", Tr.n("Listează celulele cunoscute.")),
            Map.entry("prison arrest", Tr.n("Arestă un jucător pentru numărul indicat de zile.")),
            Map.entry("prison release", Tr.n("Eliberează un jucător.")),
            Map.entry("prison cell", Tr.n("Administrează geometria celulelor.")),
            Map.entry("desk", Tr.n("Gestionează birourile de negustor; vânzarea este deschisă jucătorilor.")),
            Map.entry("desk create", Tr.n("Creează un birou legat de un NPC (nume sau UUID).")),
            Map.entry("desk add-chest", Tr.n("Armează selectarea — click dreapta pe cufere, în ordinea de "
                    + "umplere.")),
            Map.entry("desk set-price", Tr.n("Setează prețul unitar în monede de bază; 0 elimină articolul.")),
            Map.entry("desk labor", Tr.n("Comută creditarea contului de muncă pentru deținuți.")),
            Map.entry("desk quartermaster", Tr.n("Configurează biroul ca intendent de tabără din "
                    + "interdicțiile porții.")),
            Map.entry("desk ledger", Tr.n("Afișează registrul de vânzări al biroului, opțional filtrat.")),
            Map.entry("desk sell", Tr.n("Vinde bunurile transportate la biroul indicat.")),
            Map.entry("camp", Tr.n("Gestionează lagărele de muncă; statusul este deschis deținuților.")),
            Map.entry("camp register", Tr.n("Înregistrează un lagăr cu perimetrul dat (minX,minY,minZ "
                    + "maxX,maxY,maxZ).")),
            Map.entry("camp link-desk", Tr.n("Leagă biroul intendent de lagăr.")),
            Map.entry("camp link-exit", Tr.n("Leagă checkpoint-ul de ieșire care respinge deținuții.")),
            Map.entry("camp set-freedom-price", Tr.n("Prețul libertății: flat '1g 32s' sau multiplicator "
                    + "de amendă.")),
            Map.entry("camp spawn", Tr.n("Setează spawn-ul intake/release/dormitory la poziția ta.")),
            Map.entry("camp transfer", Tr.n("Transferă un deținut din celulă în custodia lagărului.")),
            Map.entry("camp status", Tr.n("Afișează creditul de muncă și ținta de libertate.")),
            Map.entry("fine", Tr.n("Deschide fluxul registrului de amenzi.")),
            Map.entry("fine book", Tr.n("Oferă registrul de amenzi.")),
            Map.entry("fine write", Tr.n("Scrie un draft de amendă.")),
            Map.entry("fine draft", Tr.n("Afișează draftul de amendă curent.")),
            Map.entry("fine issue", Tr.n("Emite amenda din draft.")),
            Map.entry("fine pay", Tr.n("Plătește o amendă.")),
            Map.entry("fine appeal", Tr.n("Depune un apel pentru o amendă.")),
            Map.entry("fine appeals", Tr.n("Listează apelurile.")),
            Map.entry("fine review", Tr.n("Revizuiește un apel.")),
            Map.entry("fine recover", Tr.n("Recuperează sau reîncearcă plata.")),
            Map.entry("fine list", Tr.n("Listează amenzile.")),
            Map.entry("fine tasks", Tr.n("Listează sarcinile de plată.")),
            Map.entry("fine accept", Tr.n("Acceptă o sarcină.")),
            Map.entry("fine complete", Tr.n("Finalizează o sarcină.")),
            Map.entry("fine refuse", Tr.n("Refuză o sarcină.")),
            Map.entry("fine arrest", Tr.n("Procesează arestarea asociată unei sarcini.")),
            Map.entry("fine warrant", Tr.n("Emite un mandat de audiere.")),
            Map.entry("fine cancel", Tr.n("Anulează o amendă.")),
            Map.entry("complaint", Tr.n("Gestionează plângeri și investigații.")),
            Map.entry("room", Tr.n("Arată și administrează camerele Straja.")),
            Map.entry("room status", Tr.n("Arată starea camerelor.")),
            Map.entry("room list", Tr.n("Listează camerele.")),
            Map.entry("room create", Tr.n("Creează o cameră.")),
            Map.entry("room assign", Tr.n("Repartizează un jucător într-o cameră.")),
            Map.entry("room release", Tr.n("Eliberează o cameră.")),
            Map.entry("archive", Tr.n("Lucrează cu dosare și documente de arhivă.")),
            Map.entry("archive role", Tr.n("Setează rolul arhivistic al unui jucător.")),
            Map.entry("archive list", Tr.n("Listează dosarele.")),
            Map.entry("archive folder", Tr.n("Administrează dosarele.")),
            Map.entry("archive folder create", Tr.n("Creează un dosar nou.")),
            Map.entry("archive folder read", Tr.n("Citește un dosar.")),
            Map.entry("archive folder close", Tr.n("Închide un dosar.")),
            Map.entry("archive folder open", Tr.n("Redeschide un dosar.")),
            Map.entry("archive sheet", Tr.n("Administrează filele și documentele dintr-un dosar.")),
            Map.entry("archive sheet new", Tr.n("Creează o filă nouă.")),
            Map.entry("archive sheet edit", Tr.n("Editează conținutul unei file.")),
            Map.entry("archive sheet recipients", Tr.n("Setează destinatarii unei file.")),
            Map.entry("archive sheet submit", Tr.n("Trimite fila spre procesare.")),
            Map.entry("archive sheet read", Tr.n("Citește o filă.")),
            Map.entry("archive sheet list", Tr.n("Listează filele unui dosar.")),
            Map.entry("archive sheet sign", Tr.n("Semnează o filă, opțional cu motiv.")),
            Map.entry("archive sheet revoke", Tr.n("Revocă o semnătură sau o filă.")),
            Map.entry("archive sheet copy", Tr.n("Copiază o filă către destinatari.")),
            Map.entry("archive sheet pack", Tr.n("Împachetează o filă într-un plic.")),
            Map.entry("archive catalog", Tr.n("Administrează aliasurile de catalog.")),
            Map.entry("identity", Tr.n("Administrează legitimațiile Straja.")),
            Map.entry("identity list", Tr.n("Listează legitimațiile înregistrate.")),
            Map.entry("identity issue", Tr.n("Emite o legitimație autentică pentru un jucător.")),
            Map.entry("identity forge", Tr.n("Emite controlat o legitimație marcată ca falsă, cu indiciu "
                    + "subtil.")),
            Map.entry("identity revoke", Tr.n("Revocă o legitimație după identificator.")),
            Map.entry("inspector", Tr.n("Administrează licențele de Inspector.")),
            Map.entry("inspector grant", Tr.n("Acordă licența de Inspector unui jucător.")),
            Map.entry("inspector revoke", Tr.n("Revocă licența de Inspector a unui jucător.")),
            Map.entry("inspector list", Tr.n("Listează licențele active din registru.")),
            Map.entry("inspector status", Tr.n("Afișează licențele tale active.")),
            Map.entry("inspector register", Tr.n("Înregistrează și marchează obiectul din mână; necesită "
                    + "licență Inspector.")),
            Map.entry("transporter", Tr.n("Administrează licențele de Transportator.")),
            Map.entry("transporter grant", Tr.n("Acordă licența de Transportator unui jucător.")),
            Map.entry("transporter revoke", Tr.n("Revocă licența de Transportator a unui jucător.")),
            Map.entry("transporter list", Tr.n("Listează licențele active din registru.")),
            Map.entry("transporter status", Tr.n("Afișează licențele tale active.")),
            Map.entry("transporter seal", Tr.n("Sigilează lada militară din mână; necesită licență "
                    + "Transportator.")),
            Map.entry("transporter unseal", Tr.n("Rupe sigiliul propriei lăzi; autoritatea poate desigila "
                    + "orice.")),
            Map.entry("artifact", Tr.n("Verifică sau revocă marcile de serie din registrul central.")),
            Map.entry("artifact check", Tr.n("Afișează adevărul din registru pentru o marcă serială.")),
            Map.entry("artifact revoke", Tr.n("Revocă o marcă serială după identificator.")),
            Map.entry("license", Tr.n("Afișează licențele Straja pe care le deții.")),
            Map.entry("book", Tr.n("Emite ghidul de patrulare al zilei cu exemplele curente de fals.")),
            Map.entry("book give", Tr.n("Înmânează ghidul de patrulare al zilei; reemiterea aceleiași "
                    + "ediții e refuzată.")),
            Map.entry("emergency", Tr.n("Gestionează starea de urgență operațională.")),
            Map.entry("emergency alert", Tr.n("Publică o alertă de urgență.")),
            Map.entry("emergency clear", Tr.n("Șterge urgența activă.")),
            Map.entry("emergency start", Tr.n("Pornește ciclul de urgență.")),
            Map.entry("emergency end", Tr.n("Încheie ciclul de urgență.")),
            Map.entry("emergency status", Tr.n("Arată starea de urgență.")),
            Map.entry("checkpoint", Tr.n("Arată sau folosește checkpoint-uri; modificările de setup cer OP "
                    + "4.")),
            Map.entry("checkpoint add", Tr.n("Adaugă un checkpoint la setup.")),
            Map.entry("checkpoint remove", Tr.n("Elimină un checkpoint din setup.")),
            Map.entry("set-checkpoint", Tr.n("Salvează checkpoint-ul curent sub identificatorul dat.")),
            Map.entry("set-mission-time", Tr.n("Schimbă timpul configurat pentru o misiune.")),
            Map.entry("set-location", Tr.n("Salvează locația curentă sub numele dat.")),
            Map.entry("setup", Tr.n("Arată checklist-ul și acțiunile de configurare ghidată.")),
            Map.entry("setup commissioner", Tr.n("Numește Comisarul din lume — mandat salvat, fără "
                    + "repornire.")),
            Map.entry("setup here", Tr.n("Configurează locațiile sediului la poziția curentă.")),
            Map.entry("setup patrol", Tr.n("Configurează patrula inițială.")),
            Map.entry("setup npcs", Tr.n("Spawnează NPC-urile lipsă în locațiile configurate.")),
            Map.entry("setup tools", Tr.n("Oferă kit-ul de unelte administrative.")),
            Map.entry("policy", Tr.n("Gestionează override-uri de politici.")),
            Map.entry("policy list", Tr.n("Listează politicile disponibile.")),
            Map.entry("policy get", Tr.n("Citește o politică.")),
            Map.entry("policy set", Tr.n("Setează o politică persistentă.")),
            Map.entry("policy reset", Tr.n("Șterge override-ul unei politici.")),
            Map.entry("commissioner", Tr.n("Gestionează identitatea Comisarului.")),
            Map.entry("commissioner status", Tr.n("Arată comisarul configurat și starea pin-ului.")),
            Map.entry("commissioner select", Tr.n("Alocă un jucător online ca Comisar și salvează UUID-ul "
                    + "în config.")),
            Map.entry("migrate", Tr.n("Importă un world legacy în store-urile native.")),
            Map.entry("npc", Tr.n("Administrează NPC-urile și registrul lor.")),
            Map.entry("npc list", Tr.n("Listează NPC-urile înregistrate.")),
            Map.entry("npc spawn", Tr.n("Spawnează un NPC la poziția indicată.")),
            Map.entry("npc assign", Tr.n("Atribuie un rol unui NPC.")),
            Map.entry("npc set-name", Tr.n("Schimbă numele unui NPC.")),
            Map.entry("npc set-skin", Tr.n("Schimbă skin-ul unui NPC.")),
            Map.entry("npc remove", Tr.n("Elimină un NPC din registru și din lume.")),
            Map.entry("npc expertise", Tr.n("Setează expertiza inspectorului: junior, veteran sau expert.")),
            Map.entry("debug", Tr.n("Rulează diagnostice locale controlate de politică.")),
            Map.entry("test", Tr.n("Rulează scenarii cu jucători virtuali în mediul local."))
    );

    private static final Map<String, HelpSpec> STRUCTURED_SPECS = Map.ofEntries(
            Map.entry("personnel", new HelpSpec("/straja personnel ...", CommandPermissions.ADMIN,
                    Tr.n("AUTHORIZE_PERSONNEL / management de personal; numirea Comisarului este separată"),
                    Tr.n("Registrul V2 de personal"), Tr.n("Scrie personnel și auditul aferent"),
                    List.of("personnel", "audit"), List.of("DENIED_APPOINTMENT", "DENIED_STALE_STATE"),
                    List.of("/straja personnel list", "/straja personnel show <player>"),
                    "/straja doctor personnel", true, "V2 — OP 3")),
            Map.entry("promotion", new HelpSpec("/straja promotion ...", CommandPermissions.ADMIN,
                    Tr.n("APPROVE_PROMOTION; aprobare independentă obligatorie"),
                    Tr.n("Petiții de promovare"), Tr.n("Scrie promotion și schimbarea de carieră"),
                    List.of("promotions", "personnel", "audit"), List.of("DENIED_SELF_APPROVAL", "DENIED_STALE_STATE"),
                    List.of("/straja promotion list", "/straja promotion approve <id>"),
                    "/straja promotion show <id>", true, "V2 — OP 3")),
            Map.entry("document", new HelpSpec("/straja document ...", CommandPermissions.ADMIN,
                    Tr.n("ISSUE_DOCUMENT; emitentul și stația sunt validate server-side"),
                    Tr.n("Documente, instrumente și reprinturi"), Tr.n("Consumă doar o singură dată un "
                            + "instrument; persistă dovada"),
                    List.of("documents", "operations", "audit"), List.of("DENIED_AUTHORIZATION", "OPERATION_PAYLOAD_MISMATCH"),
                    List.of("/straja document list", "/straja document reprint <id> <key>"),
                    "/straja doctor operations", true, "V2 — OP 3")),
            Map.entry("equipment", new HelpSpec("/straja equipment ...", CommandPermissions.ADMIN,
                    Tr.n("ISSUE_DOCUMENT pentru emitere; WAIVE_EQUIPMENT_DEBT pentru derogări"),
                    Tr.n("Registru line-level de echipament și datorii"), Tr.n("Scrie issue, delivery, "
                            + "return și dovada de predare"),
                    List.of("equipment", "documents", "operations"), List.of("DELIVERY_EXCEEDS_REQUEST", "DENIED_AUTHORIZATION"),
                    List.of("/straja equipment ledger <player>", "/straja equipment return <player> <item> <qty>"),
                    "/straja doctor equipment", true, "V2 — OP 3")),
            Map.entry("mobilization", new HelpSpec("/straja mobilization ...", CommandPermissions.ADMIN,
                    Tr.n("MOBILIZE_SPECIALISTS și scope activ pentru operațiuni profesionale"),
                    Tr.n("Ordinele de mobilizare ale specialiștilor"), Tr.n("Muster/end/cancel și "
                            + "decontarea sunt idempotente"),
                    List.of("mobilizations", "settlements", "audit"), List.of("DENIED_MOBILIZATION_REQUIRED", "INVALID_STATE"),
                    List.of("/straja mobilization list", "/straja mobilization end <id>"),
                    "/straja settlement show <id>", true, "V2 — OP 3")),
            Map.entry("settlement", new HelpSpec("/straja settlement ...", CommandPermissions.ADMIN,
                    Tr.n("Acces administrativ; payout-ul folosește doar CurrencyProvider"),
                    Tr.n("Entitlements și plăți exactly-once"), Tr.n("Payout-ul este precedat de "
                            + "persistarea stării IN_PROGRESS"),
                    List.of("settlements", "audit"), List.of("FAILED_RETRYABLE", "REVIEW", "VOID"),
                    List.of("/straja settlement retry <id>", "/straja settlement reconcile"),
                    "/straja settlement show <id>", true, "V2 — OP 3")),
            Map.entry("outbox", new HelpSpec("/straja outbox ...", CommandPermissions.ADMIN,
                    Tr.n("Allowlist de evenimente și payload redacted"),
                    Tr.n("Coada persistentă de notificări outbound"), Tr.n("Trimite asincron; retry și "
                            + "dead-letter fără secret"),
                    List.of("outbox"), List.of("RETRY", "DEAD_LETTER"),
                    List.of("/straja outbox status", "/straja outbox test"),
                    "/straja outbox retry <id>", true, "V2 — OP 3/4"))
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
                help.requires(source -> source.hasPermission(ADMIN_PERMISSION));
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
        if (!source.hasPermission(ADMIN_PERMISSION)) {
            source.sendFailure(refusal("straja.cmd.help_op", "straja.remedy.ask_comisar"));
            return 0;
        }

        int permission = permissionLevel(commandKey);
        if (permission > effectivePermission(source)) {
            source.sendFailure(refusal("straja.cmd.command_op", "straja.remedy.ask_comisar", permission));
            return 0;
        }
        HelpSpec spec = STRUCTURED_SPECS.get(commandKey);
        if (spec == null) {
            send(source, List.of(
                    Tr.t("§lAjutor Straja: %s", displayPath),
                    Tr.t("Descriere: %s", description(commandKey)),
                    Tr.t("Acces: %s", accessLabel(permission))
            ));
        } else {
            List<String> metadata = new ArrayList<>(List.of(
                    Tr.t("§lAjutor Straja: %s", displayPath),
                    Tr.t("Scop: %s", Tr.t(spec.purpose())),
                    Tr.t("Acces: %s", accessLabel(spec.permissionLevel())),
                    Tr.t("Autoritate: %s", Tr.t(spec.domainAuthorization())),
                    Tr.t("Efecte: %s", Tr.t(spec.sideEffects())),
                    Tr.t("Persistă: %s", String.join(", ", spec.persistentRecords())),
                    Tr.t("Erori: %s", String.join(", ", spec.errorCodes()))
            ));
            if (!spec.recoveryCommand().isBlank()) metadata.add(Tr.t("Recuperare: %s", spec.recoveryCommand()));
            metadata.add(Tr.t("Sensibil: %s", (spec.sensitive() ? Tr.t("da") : Tr.t("nu"))));
            send(source, metadata);
        }

        List<String> children = new ArrayList<>();
        for (CommandNode<CommandSourceStack> child : node.getChildren()) {
            if ("help".equals(child.getName())) continue;
            String childDisplay = child instanceof ArgumentCommandNode<?, ?>
                    ? child.getUsageText() : child.getName();
            String childKey = child instanceof ArgumentCommandNode<?, ?>
                    ? commandKey : append(commandKey, child.getName());
            int childPermission = permissionLevel(childKey);
            if (childPermission > effectivePermission(source)) continue;
            String syntax = displayPath + " " + childDisplay;
            children.add("  " + syntax + " — " + description(childKey));
        }
        if (!children.isEmpty()) {
            send(source, List.of(Tr.t("Subcomenzi:")));
            send(source, children);
        }
        if (node.getChild("help") != null) {
            send(source, List.of(Tr.t("Detalii: %s help", displayPath)));
        }
        return 1;
    }

    private static void send(CommandSourceStack source, List<String> lines) {
        for (String line : lines) source.sendSystemMessage(Component.literal(line));
    }

    /** Bare /straja, /straja help and /straja ajutor entry point for every audience. */
    static int showRoot(CommandContext<CommandSourceStack> ctx) {
        return sendRoot(ctx.getSource());
    }

    private static int sendRoot(CommandSourceStack source) {
        int permission = effectivePermission(source);
        if (permission >= ADMIN_PERMISSION) {
            send(source, rootHelpLines(permission));
            return 1;
        }
        for (Component line : playerHelp()) source.sendSystemMessage(line);
        return 1;
    }

    static List<String> rootHelpLines(int permission) {
        List<String> lines = new ArrayList<>();
        lines.add(Tr.t("§lStraja — help administrativ"));
        lines.add(Tr.t("Detalii: /straja <comandă> help"));
        lines.add(Tr.t("Ajutorul este disponibil de la OP 3; setup-ul cere OP 4."));
        String section = "";
        for (RootEntry entry : ROOT_ENTRIES) {
            if (entry.permission() > permission) continue;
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
        if (command == null || command.isBlank()) return Tr.t("Indexul comenzilor Straja.");
        String last = command.substring(command.lastIndexOf(' ') + 1);
        if (last.startsWith("<")) return Tr.t("Completează parametrul %s.", last);
        if (!command.contains(" ")) return Tr.t("Execută «%s».", last);
        return Tr.t("Execută operațiunea «%s» din fluxul %s.", last,
                command.substring(0, command.lastIndexOf(' ')));
    }

    private static int effectivePermission(CommandSourceStack source) {
        return source.hasPermission(SETUP_PERMISSION) ? SETUP_PERMISSION
                : source.hasPermission(ADMIN_PERMISSION) ? ADMIN_PERMISSION : 0;
    }

    private static String accessLabel(int permission) {
        return permission == 0 ? "public"
                : "OP " + permission;
    }
}
