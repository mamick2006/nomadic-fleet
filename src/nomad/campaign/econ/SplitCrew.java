package nomad.campaign.econ;

public final class SplitCrew {

  private SplitCrew() {
  }

  public static float moving(float crew, float personnel, float capacityAfter, float minCrewGone,
      float maxCrewGone) {
    float over = Math.max(0f, personnel - Math.max(0f, capacityAfter));
    float want = Math.max(Math.max(0f, minCrewGone), Math.min(Math.max(0f, maxCrewGone), over));
    return (float) Math.floor(Math.min(Math.max(0f, crew), want));
  }

  public static float afterLoss(float held, float survivorsMinCrew, float lostMinCrew) {
    float kept = Math.max(0f, survivorsMinCrew);
    float gone = Math.max(0f, lostMinCrew);
    if (held <= 0f) {
      return 0f;
    }
    if (gone <= 0f) {
      return held;
    }
    return (float) Math.floor(held * kept / (kept + gone));
  }
}
