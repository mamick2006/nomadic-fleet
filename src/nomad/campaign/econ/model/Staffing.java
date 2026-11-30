package nomad.campaign.econ.model;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.Work;

public final class Staffing {

  private Staffing() {
  }

  static final float EPS = 1e-4f;

  public static final Comparator<WorkState> ORDER = new Comparator<WorkState>() {
    @Override
    public int compare(WorkState a, WorkState b) {
      int byPriority = a.priority().ordinal() - b.priority().ordinal();
      return byPriority != 0 ? byPriority : a.order - b.order;
    }
  };

  static final class Plan {

    private final Map<String, Float> own = new LinkedHashMap<String, Float>();
    float working;
    float nextTakenAt = Float.POSITIVE_INFINITY;
    final java.util.Set<String> returning = new java.util.HashSet<String>();

    boolean staffed(String workId) {
      return own.containsKey(workId);
    }
  }

  public static float coreStaffMult(List<String> items, EconConstants shared) {
    float cut = 0f;
    if (has(items, Work.ALPHA_CORE)) {
      cut += shared.itemCoreStaffAlpha;
    }
    if (has(items, Work.BETA_CORE)) {
      cut += shared.itemCoreStaffBeta;
    }
    if (has(items, Work.GAMMA_CORE)) {
      cut += shared.itemCoreStaffGamma;
    }
    return Math.max(0f, 1f - cut);
  }

  public static float staffNeed(String workId, WorkSize def, List<String> items,
      boolean normalOrStory, EconConstants shared) {
    if (def == null) {
      return 0f;
    }
    float need = def.staff;
    boolean militia = Works.GUNNERY_RANGE.equals(workId)
        || Works.DAMAGE_CONTROL_ROOM.equals(workId);
    if (militia && has(items, Work.DRONE_REPLICATOR)) {
      need *= Math.max(0f, 1f - shared.itemDroneReplicatorStaff);
    }
    return need * coreStaffMult(items, shared);
  }

  static Plan plan(TickSheet t) {
    return plan(t, t.residents);
  }

  static Plan plan(TickSheet t, float residents) {
    Plan plan = new Plan();
    float aboard = Math.max(0f, residents);
    float h = holdShare(t);
    float left = Math.max(0f, aboard * (1f - h));
    int places = Roster.limit(aboard, t.k);
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      if (w == null || !w.isBuilt() || w.mothballed || w.suspended
          || run.status == WorkStatus.IDLE) {
        continue;
      }
      if (w.prereqUnmet) {
        if (aboard < run.returnsAtResidents) {
          plan.nextTakenAt = Math.min(plan.nextTakenAt, run.returnsAtResidents);
          continue;
        }
      }
      boolean counted = Roster.counts(t.catalog.work(run.id));
      if (counted && places <= 0) {
        plan.nextTakenAt = Math.min(plan.nextTakenAt, Roster.nextAt(aboard, t.k));
        continue;
      }
      if (counted) {
        places--;
      }
      if (w.prereqUnmet || w.standingDown) {
        plan.returning.add(run.id);
      }
      float need = staffNeed(run.id, run.def, t.s.items, t.s.normalOrStory, t.shared);
      if (need > left + EPS) {
        plan.nextTakenAt = Math.min(plan.nextTakenAt, takenAt(plan.working + need, h));
        continue;
      }
      plan.own.put(run.id, Float.valueOf(need));
      plan.working += need;
      left -= need;
    }
    return plan;
  }

  static float holdShare(TickSheet t) {
    return Math.min(1f, BasicNeeds.holdResidents(t.s, 1f, t.requirementFactor(), t.k));
  }

  private static float takenAt(float staff, float h) {
    return h >= 1f ? Float.POSITIVE_INFINITY : staff / (1f - h) - EPS;
  }

  private static float slack(float headCount) {
    return 1e-3f + 2e-6f * Math.abs(headCount);
  }

  static float roomBeforeTaken(TickSheet t, float cap) {
    if (!(cap > 0f)) {
      return 0f;
    }
    if (t.unstaffedCount() == 0 && t.standingDownCount() == 0 && !t.anyReturnsAtResidents()) {
      return cap;
    }
    float aboard = Math.max(0f, t.residents);
    NeedsLevel now = t.needs.level;
    float held = aboard;
    float at = Float.POSITIVE_INFINITY;
    for (int pass = 0; pass <= 3 * t.runs.size(); pass++) {
      at = plan(t, held).nextTakenAt;
      if (at - aboard >= cap) {
        return cap;
      }
      float past = at + slack(at);
      Plan taken = plan(t, past);
      float factor = taken.returning.isEmpty() ? t.requirementFactor()
          : Requirement.read(t.works, t.s.installedItems(), t.catalog, t.k,
              taken.returning).factor;
      NeedsLevel level = BasicNeeds.read(t.spaceLeftForNeeds(),
          past - taken.working, past, t.s.normalOrStory, t.s.storyDifficulty, factor,
          t.k).level;
      if (level.ordinal() < now.ordinal()) {
        break;
      }
      held = past;
    }
    return Math.max(0f, Math.min(cap, at - slack(at) - aboard));
  }

  static float roomToReturn(TickSheet t, NeedsLevel floor, float berths, float held) {
    if (t.unstaffedCount() == 0 && t.standingDownCount() == 0 && !t.anyReturnsAtResidents()) {
      return 0f;
    }
    float aboard = Math.max(0f, t.residents);
    float from = aboard;
    for (int pass = 0; pass <= 3 * t.runs.size(); pass++) {
      Plan before = plan(t, from);
      float at = before.nextTakenAt;
      float past = at + slack(at);
      if (!(past - aboard <= berths)) {
        return 0f;
      }
      Plan taken = plan(t, past);
      from = past;
      if (past - aboard <= held || before.own.keySet().containsAll(taken.own.keySet())) {
        continue;
      }
      float factor = taken.returning.isEmpty() ? t.requirementFactor()
          : Requirement.read(t.works, t.s.installedItems(), t.catalog, t.k,
              taken.returning).factor;
      float spaceRoom = BasicNeeds.room(floor, t.spaceLeftForNeeds(), aboard, t.s.normalOrStory,
          t.s.storyDifficulty, factor, t.k);
      NeedsLevel level = BasicNeeds.read(t.spaceLeftForNeeds(), past - taken.working, past,
          t.s.normalOrStory, t.s.storyDifficulty, factor, t.k).level;
      if (level.ordinal() < floor.ordinal() || past - aboard > spaceRoom) {
        return 0f;
      }
      return past - aboard;
    }
    return 0f;
  }

  public static boolean unstaffedByMin(TickSheet t, FlotillaState s, String workId,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    TickSheet.WorkRun run = t.run(workId);
    if (run == null || run.status != WorkStatus.UNSTAFFED || s.minLevel == null
        || s.minLevel == NeedsLevel.NON_EXISTENT) {
      return false;
    }
    FlotillaState c = s.copy();
    c.minLevel = NeedsLevel.NON_EXISTENT;
    TickSheet.WorkRun without = FlotillaTick.preview(c, catalog, k, shared).run(workId);
    return without != null && without.status != WorkStatus.UNSTAFFED;
  }

  public static float shortOf(TickSheet t, String workId) {
    float aboard = Math.max(0f, t.residents);
    float h = holdShare(t);
    float before = 0f;
    for (TickSheet.WorkRun run : t.runs.values()) {
      if (run.id.equals(workId)) {
        float at = takenAt(before + run.staffNeed, h);
        return Float.isInfinite(at) ? at : Math.max(0f, at - aboard);
      }
      before += run.staffOwn;
    }
    return 0f;
  }

  public static float held(TickSheet t) {
    return Math.max(0f, t.residents) * holdShare(t);
  }

  public static final class Running {

    public final boolean inOrder;
    public final boolean covered;
    public final float shortBy;
    public final boolean woken;
    public final BasicNeeds.Reading needs;
    private final java.util.Set<String> staffed;

    Running(boolean inOrder, boolean covered, float shortBy, boolean woken,
        BasicNeeds.Reading needs, java.util.Set<String> staffed) {
      this.inOrder = inOrder;
      this.covered = covered;
      this.shortBy = shortBy;
      this.woken = woken;
      this.needs = needs;
      this.staffed = staffed;
    }

    public boolean runs(TickSheet.WorkRun other) {
      return other != null && other.status == WorkStatus.RUNNING
          && (!woken || staffed.contains(other.id));
    }
  }

  public static Running running(TickSheet t, String workId) {
    TickSheet.WorkRun self = t == null ? null : t.run(workId);
    if (self == null) {
      return null;
    }
    java.util.Set<String> staffed = new java.util.HashSet<String>();
    float left = Math.max(0f, t.residents) - held(t);
    float working = 0f;
    float atTurn = 0f;
    boolean inOrder = false;
    for (TickSheet.WorkRun run : t.runs.values()) {
      boolean tried = run.status == WorkStatus.RUNNING
          || (run == self && (run.status == WorkStatus.IDLE
              || run.status == WorkStatus.UNSTAFFED));
      if (!tried) {
        continue;
      }
      if (run == self) {
        atTurn = left;
        inOrder = true;
      }
      if (run.staffNeed > left + EPS) {
        continue;
      }
      staffed.add(run.id);
      working += run.staffNeed;
      left -= run.staffNeed;
    }
    boolean covered = staffed.contains(workId);
    float h = holdShare(t);
    float shortBy = !inOrder || covered ? 0f
        : h >= 1f ? Float.POSITIVE_INFINITY
        : Math.max(0f, self.staffNeed - atTurn) / (1f - h);
    boolean woken = self.status == WorkStatus.IDLE && covered;
    BasicNeeds.Reading needs = woken
        ? BasicNeeds.use(BasicNeeds.read(t.needs.haveSpace, t.residents - working, t.residents,
            t.s.normalOrStory, t.s.storyDifficulty, t.requirementFactor(), t.k), t.s,
            t.residents, t.k)
        : t.needs;
    return new Running(inOrder, covered, shortBy, woken, needs, staffed);
  }

  static void assign(TickSheet t) {
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      run.staffNeed = staffNeed(run.id, run.def, t.s.items, t.s.normalOrStory, t.shared);
      run.staffOwn = 0f;
      if (w != null && w.suspended) {
        run.status = WorkStatus.SUSPENDED;
      } else if (w == null || !w.isBuilt()) {
        run.status = WorkStatus.BUILDING;
      } else if (w.mothballed) {
        run.status = WorkStatus.MOTHBALLED;
      } else if (w.prereqUnmet) {
        run.status = WorkStatus.LACKING;
      } else if (w.standingDown) {
        run.status = WorkStatus.STANDING_DOWN;
      } else {
        run.status = WorkStatus.RUNNING;
      }
    }
    do {
      Plan plan = plan(t);
      for (TickSheet.WorkRun run : t.runs.values()) {
        if (run.status == WorkStatus.RUNNING || run.status == WorkStatus.UNSTAFFED) {
          boolean staffed = plan.staffed(run.id);
          run.status = staffed ? WorkStatus.RUNNING : WorkStatus.UNSTAFFED;
          run.staffOwn = staffed ? run.staffNeed : 0f;
        }
      }
      t.working = plan.working;
      BasicNeeds.level(t);
    } while (Production.markIdle(t));
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      if (w == null) {
        continue;
      }
      boolean has = run.status == WorkStatus.RUNNING;
      boolean idle = run.status == WorkStatus.IDLE;
      if (w.staffed && run.status == WorkStatus.UNSTAFFED) {
        t.event(FlotillaEvent.Type.WORK_UNSTAFFED, run.id, run.staffNeed);
      } else if (!w.staffed && has && wasWaiting(t.s.work(run.id))) {
        t.event(FlotillaEvent.Type.WORK_STAFFED, run.id, run.staffNeed);
      }
      w.staffed = has || idle;
    }
  }

  private static boolean wasWaiting(WorkState before) {
    return before != null && before.isBuilt() && !before.suspended && !before.staffed
        && !before.standingDown && !before.prereqUnmet;
  }

  private static boolean has(List<String> list, String id) {
    return list != null && list.contains(id);
  }
}
