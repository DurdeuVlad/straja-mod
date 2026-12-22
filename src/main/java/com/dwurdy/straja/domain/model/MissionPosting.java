package com.dwurdy.straja.domain.model;

import java.util.ArrayList;
import java.util.List;

/** An order pinned to the mission board. Each player who takes it gets a mission of their own. */
public class MissionPosting {
    public String id = "";
    public String issuer = "";
    public String issuerUuid = "";
    public int issuerRank;
    /** Objective as written, including a goal tag. */
    public String objective = "";
    /** Time to finish, counted from the moment a player takes it. */
    public int minutes;
    public int reward;
    public int xpReward;
    public int minimumRank = 1;
    public int copiesLeft;
    public boolean supersedesPatrol;
    public String templateId = "";
    /** The issuer budget holds the reward of every copy still on the board. */
    public String issuerBudgetKey = "";
    public List<String> takenBy = new ArrayList<>();
    public long postedAt;
    public long expiresAt;
}
