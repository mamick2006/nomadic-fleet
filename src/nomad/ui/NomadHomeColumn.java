package nomad.ui;

import static nomad.ui.NomadHero.label;

import java.awt.Color;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;
import nomad.campaign.econ.model.BasicNeeds;
import nomad.campaign.econ.model.NeedsLevel;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.split.NomadSplitter;
import nomad.ui.NomadHero.Face;

public final class NomadHomeColumn {

  private NomadHomeColumn() {
  }

  static final String FALLBACK_PICTURE = "nomad_work_illus_basic_needs";

  private static final Color DIM = new Color(95, 95, 95);
  private static final int TRACK_ALPHA = 90;

  static final NomadText.Measure VALUE = new NomadText.Measure() {
    @Override
    public float width(String s) {
      return s == null || s.isEmpty() ? 0f
          : Global.getSettings().computeStringWidth(s, Fonts.INSIGNIA_VERY_LARGE);
    }
  };

  private static final NomadWorkCardModel.Strings SPLIT = new NomadWorkCardModel.Strings() {
    @Override
    public String get(String key, Object... args) {
      return NomadStrings.get("nomad_split", key, args);
    }
  };

  public static float build(CustomPanelAPI panel, float w, float h, NomadFlotillaView view) {
    float heroH = NomadGrid.Screen.heroH(w, h, NomadPanelFigures.listed(view.standing).size());
    boolean minOpen = NomadStoresPanel.needsRowOpen();
    NomadGrid.Box crewAt = NomadHomeFigures.layout(w, h, heroH, 0f, minOpen).crew;
    float crewUsed = NomadCrewPanel.build(sub(panel, crewAt), w, view);
    SpaceText words = new SpaceText(view);
    NomadHomeFigures.Layout at = NomadHomeFigures.layout(w, h, heroH, crewUsed, minOpen,
        words.twoRows(w));

    hero(panel, at, view);
    lines(panel, at, view);
    hover(panel, at.heroHover, NomadNeedsTip.hero(view));
    minButton(panel, at, view, minOpen);
    migrantsButton(panel, at, view);
    if (minOpen) {
      minRow(panel, at, view);
    }
    space(panel, at, view);

    float storesUsed = NomadStoresPanel.build(sub(panel, at.stores), w, at.stores.h, view);
    return at.stores.y + storesUsed;
  }

  private static CustomPanelAPI sub(CustomPanelAPI panel, NomadGrid.Box box) {
    CustomPanelAPI p = panel.createCustomPanel(box.w, box.h, NomadUi.consoleRow());
    panel.addComponent(p).inTL(box.x, box.y);
    return p;
  }

  private static void hero(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    boolean paused = view.paused;
    NeedsLevel level = paused ? view.state.priorLevel : level(view.sheet.needs);
    String caption = NomadStrings.get("nomad_flotilla", "panels_needs_title");
    float captionW = NomadText.need(caption, NomadUi.BUTTON);

    Hero chrome = new Hero(at, captionW);
    chrome.picture = NomadHero.sprite(pictureKey(level), at.hero.w / at.hero.h);
    chrome.dim = paused || level == NeedsLevel.NON_EXISTENT;
    chrome.pips = NomadHomeFigures.pipsDrawn(paused);
    chrome.lit = NomadHomeFigures.pipsLit(level, paused);
    chrome.pipColor = paused || level == null ? NomadUi.gray() : levelColor(level);
    CustomPanelAPI back = panel.createCustomPanel(at.hero.w, at.hero.h, chrome);
    panel.addComponent(back).inTL(at.hero.x, at.hero.y);

    float left = NomadHomeFigures.HERO_INSET;
    label(panel, left, at.captionY(), captionW, NomadHomeFigures.LINE_H, caption, NomadUi.base(),
        Alignment.LMID, Face.CAPTION);

    float rightW = 0f;
    if (!paused) {
      String effCaption = NomadStrings.get("nomad_flotilla", "panels_eff_title");
      String eff = NomadUi.pct(view.sheet.efficiency);
      float effCaptionW = NomadText.need(effCaption, NomadUi.BUTTON);
      float effW = NomadText.need(eff, VALUE);
      rightW = Math.max(effCaptionW, effW);
      label(panel, at.textRight() - effCaptionW, at.captionY(), effCaptionW,
          NomadHomeFigures.LINE_H, effCaption, NomadUi.base(), Alignment.RMID, Face.CAPTION);
      label(panel, at.textRight() - effW, at.valueY(), effW, NomadHomeFigures.VALUE_H, eff,
          efficiencyColor(view.sheet.efficiency), Alignment.RMID, Face.VALUE);
    }

    String name = paused
        ? NomadWorkCardModel.shownName(NomadWorkCardModel.Shown.PAUSED, NomadFlotillaView.FLOTILLA)
        : NomadFlotillaView.levelName(level);
    float nameBox = at.leftBox(rightW);
    label(panel, left, at.valueY(), nameBox, NomadHomeFigures.VALUE_H,
        NomadText.fit(name, nameBox, VALUE), paused ? NomadUi.bad() : levelColor(level),
        Alignment.LMID, Face.VALUE);
  }

  public static String pictureKey(NeedsLevel level) {
    if (level == null) {
      return FALLBACK_PICTURE;
    }
    NeedsLevel shown = level == NeedsLevel.NON_EXISTENT ? NeedsLevel.DECREPIT : level;
    String key = "nomad_needs_illus_" + shown.key;
    try {
      String path = Global.getSettings().getSpriteName("illustrations", key);
      return path == null || path.isEmpty() ? FALLBACK_PICTURE : key;
    } catch (Exception e) {
      return FALLBACK_PICTURE;
    }
  }

  private static final class Hero extends BaseCustomUIPanelPlugin {

    private final NomadHomeFigures.Layout at;
    private final float captionW;
    private final Color edge = NomadUi.dark();
    private final Color pipEdge = mix(NomadUi.dark(), NomadUi.base(), 0.25f);
    private final Color pipGround = mix(Color.BLACK, NomadUi.dark(), 0.3f);
    SpriteAPI picture;
    boolean dim;
    int pips;
    int lit;
    Color pipColor;
    private PositionAPI pos;

    Hero(NomadHomeFigures.Layout at, float captionW) {
      this.at = at;
      this.captionW = captionW;
    }

    @Override
    public void positionChanged(PositionAPI position) {
      this.pos = position;
    }

    @Override
    public void render(float alphaMult) {
      if (pos == null) {
        return;
      }
      float x = pos.getX();
      float y = pos.getY();
      float w = at.hero.w;
      float h = at.hero.h;
      NomadHero.picture(x, y, w, h, picture, dim ? DIM : Color.WHITE, alphaMult);
      NomadHero.band(x, y, w, alphaMult);
      for (int i = 0; i < pips; i++) {
        NomadGrid.Box p = at.pip(i, captionW);
        float px = x + p.x;
        float py = y + h - p.bottom();
        if (i < lit) {
          NomadGl.fillRect(px, py, p.w, p.h, pipColor, 255, alphaMult);
        } else {
          NomadGl.box(px, py, p.w, p.h, pipGround, 255, pipEdge, 255, alphaMult);
        }
      }
      NomadHero.border(x, y, w, h, edge, alphaMult);
    }
  }

  static String minName(NeedsLevel level) {
    return level == NeedsLevel.NON_EXISTENT ? NomadStrings.get("nomad_flotilla", "needs_min_none")
        : NomadFlotillaView.levelName(level);
  }

  private static void minButton(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      final NomadFlotillaView view, boolean open) {
    NomadGrid.Box box = at.minButton;
    final NomadHomeFigures.MinWarning warn = NomadHomeFigures.minWarning(view.state, view.sheet,
        view.catalog, view.rules, view.shared);
    final boolean below = warn.mark;
    final java.util.List<String> suspends = new java.util.ArrayList<String>();
    for (String id : warn.suspends) {
      suspends.add(NomadFlotillaView.workName(view.catalog, id));
    }
    String word = NomadStrings.get("nomad_flotilla", "needs_min_button",
        minName(view.state.minLevel));
    float markW = below ? NomadHomeFigures.MARK_STEP : 0f;
    NomadGrid.Box drawn = NomadHomeFigures.minButton(NomadUi.BUTTON.width(word), below);
    float bw = drawn.w - markW;
    CustomPanelAPI p = sub(panel, drawn);
    if (below) {
      NomadMark.add(p, 0f, 2f, NomadHomeFigures.MARK, NomadUi.warn());
    }
    TooltipMakerAPI cell = NomadCell.element(p, bw, box.h);
    com.fs.starfarer.api.ui.ButtonAPI b = cell.addButton(word,
        NomadWorkActions.id(NomadWorkActions.Verb.NEEDS_OPEN), NomadUi.base(), NomadUi.dark(),
        Alignment.MID, com.fs.starfarer.api.ui.CutStyle.NONE, bw, box.h, 0f);
    if (open) {
      b.highlight();
    }
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadStrings.get("nomad_flotilla", "needs_min_tip"), 0f);
        if (below) {
          t.addPara(NomadStrings.get("nomad_flotilla", "needs_min_short"), NomadUi.warn(), 10f);
        }
        works(t, suspends, "needs_min_stops_one", "needs_min_stops_many", NomadUi.warn());
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(p, cell, markW, 0f);
  }

  static String migrantsFace(boolean allowed) {
    return NomadStrings.get("nomad_flotilla", "migrants_button",
        NomadStrings.get("nomad_flotilla", allowed ? "migrants_yes" : "migrants_no"));
  }

  private static void migrantsButton(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    String word = migrantsFace(!view.state.migrantsOff);
    float bw = NomadHomeFigures.migrantsW(NomadUi.BUTTON.width(migrantsFace(true)),
        NomadUi.BUTTON.width(migrantsFace(false)));
    NomadGrid.Box box = NomadHomeFigures.migrantsButton(at.w, bw);
    CustomPanelAPI p = sub(panel, box);
    TooltipMakerAPI cell = NomadCell.element(p, box.w, box.h);
    cell.addButton(word, NomadWorkActions.id(NomadWorkActions.Verb.MIGRANTS), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, com.fs.starfarer.api.ui.CutStyle.NONE, box.w, box.h, 0f);
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadStrings.get("nomad_flotilla", "migrants_tip"), 0f);
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(p, cell, 0f, 0f);
  }

  private static void minRow(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      final NomadFlotillaView view) {
    NomadGrid.Box box = at.minRow;
    CustomPanelAPI p = sub(panel, box);
    NeedsLevel[] levels = NeedsLevel.values();
    float gap = 2f;
    float[] widths = new float[levels.length];
    float sum = 0f;
    for (int i = 0; i < levels.length; i++) {
      widths[i] = NomadUi.BUTTON.width(minName(levels[i])) + 4f;
      sum += widths[i];
    }
    float extra = (box.w - gap * (levels.length - 1) - sum) / levels.length;
    float x = 0f;
    for (int i = 0; i < levels.length; i++) {
      final NeedsLevel level = levels[i];
      float bw = extra >= 0f ? widths[i] + extra
          : (box.w - gap * (levels.length - 1)) / levels.length;
      String word = NomadText.fit(minName(level), bw - 2f, NomadUi.BUTTON);
      TooltipMakerAPI cell = NomadCell.element(p, bw, box.h);
      com.fs.starfarer.api.ui.ButtonAPI b = cell.addButton(word,
          NomadWorkActions.id(NomadWorkActions.Verb.NEEDS_MIN, level.key), NomadUi.base(),
          NomadUi.dark(), Alignment.MID, com.fs.starfarer.api.ui.CutStyle.NONE, bw, box.h, 0f);
      if (level == view.state.minLevel) {
        b.highlight();
      }
      cell.addTooltipToPrevious(NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
        @Override
        public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
          minPickTip(t, view, level);
        }
      }), TooltipMakerAPI.TooltipLocation.BELOW, false);
      NomadCell.place(p, cell, x, 0f);
      x += bw + gap;
    }
  }

  private static void minPickTip(TooltipMakerAPI t, NomadFlotillaView view, NeedsLevel level) {
    TickSheet now = view.sheet;
    float residents = now.residents;
    float factor = now.requirementFactor();
    if (level == NeedsLevel.NON_EXISTENT) {
      t.addPara(NomadStrings.get("nomad_flotilla", "needs_min_pick_none"), 0f);
    } else {
      String space = NomadHomeFigures.whole(BasicNeeds.holdSpace(level, residents,
          view.state.normalOrStory, view.state.storyDifficulty, factor, view.rules));
      String heads = NomadPanelFigures.heads(BasicNeeds.holdResidents(level, residents,
          view.state.normalOrStory, view.state.storyDifficulty, factor, view.rules));
      LabelAPI l = t.addPara(NomadStrings.get("nomad_flotilla", "needs_min_pick", space, heads),
          0f);
      l.setHighlight(space, heads);
      l.setHighlightColor(NomadUi.hl());
    }
    if (view.paused || level == view.state.minLevel) {
      return;
    }
    nomad.campaign.econ.model.FlotillaState c = view.state.copy();
    c.minLevel = level;
    TickSheet then = nomad.campaign.econ.model.FlotillaTick.preview(c, view.catalog, view.rules,
        view.shared);
    java.util.List<String> stops = new java.util.ArrayList<String>();
    java.util.List<String> starts = new java.util.ArrayList<String>();
    for (TickSheet.WorkRun run : now.runs.values()) {
      TickSheet.WorkRun after = then.run(run.id);
      boolean was = run.status == nomad.campaign.econ.model.WorkStatus.RUNNING
          || run.status == nomad.campaign.econ.model.WorkStatus.IDLE;
      boolean is = after != null && (after.status == nomad.campaign.econ.model.WorkStatus.RUNNING
          || after.status == nomad.campaign.econ.model.WorkStatus.IDLE);
      String name = NomadFlotillaView.workName(view.catalog, run.id);
      if (was && !is) {
        stops.add(name);
      } else if (!was && is) {
        starts.add(name);
      }
    }
    for (String id : nomad.campaign.econ.model.Capacity.wouldSuspend(c, view.catalog,
        view.rules, view.shared)) {
      TickSheet.WorkRun run = now.run(id);
      String name = NomadFlotillaView.workName(view.catalog, id);
      if (run != null && (run.status == nomad.campaign.econ.model.WorkStatus.RUNNING
          || run.status == nomad.campaign.econ.model.WorkStatus.IDLE) && !stops.contains(name)) {
        stops.add(name);
      }
    }
    for (nomad.campaign.econ.model.WorkState w : view.state.works) {
      String name = NomadFlotillaView.workName(view.catalog, w.id);
      if (w.suspended && !starts.contains(name)
          && nomad.campaign.econ.model.Capacity.wouldReturn(c, w.id, view.catalog, view.rules,
              view.shared)
          && !nomad.campaign.econ.model.Capacity.wouldReturn(view.state, w.id, view.catalog,
              view.rules, view.shared)) {
        starts.add(name);
      }
    }
    works(t, stops, "needs_min_stops_one", "needs_min_stops_many", NomadUi.warn());
    works(t, starts, "needs_min_starts_one", "needs_min_starts_many", NomadUi.good());
  }

  private static void works(TooltipMakerAPI t, java.util.List<String> names, String one,
      String many, Color c) {
    if (names.isEmpty()) {
      return;
    }
    String text = names.size() == 1 ? NomadStrings.get("nomad_flotilla", one, names.get(0))
        : NomadStrings.get("nomad_flotilla", many, joined(names));
    t.addPara(text, c, 10f);
  }

  private static String joined(java.util.List<String> names) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < names.size(); i++) {
      if (i > 0) {
        sb.append(", ");
      }
      sb.append(names.get(i));
    }
    return sb.toString();
  }

  private static void lines(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    float w = at.w;
    if (view.paused) {
      String rate = NomadUi.pct(view.shared.pausedDecay);
      line(panel, at.line1, NomadStrings.get("nomad_flotilla", "needs_effect_none_run") + " "
          + NomadStrings.get("nomad_flotilla", "needs_effect_leave", rate), NomadUi.bad(), null);
      line(panel, at.line2, NomadStrings.get("nomad_flotilla", "ui2_needs_paused_cure"),
          NomadUi.text(), null);
      return;
    }
    if (view.state.detached) {
      String detached = NomadStrings.get("nomad_flotilla", "screen_not_live_detached");
      float owed = view.sheet.suppliesOwed;
      NomadSplitter.DetachedWhere where = owed >= 0.5f ? null : NomadSplitter.detachedWhere();
      if (where == null) {
        line(panel, at.line1, detached, NomadUi.warn(), null);
        if (owed >= 0.5f) {
          line(panel, at.line2, NomadStrings.get("nomad_split", "detach_summary_owed",
              Misc.getWithDGS(Math.round(owed))), NomadUi.warn(), null);
        }
        return;
      }
      String[] two = NomadHomeFigures.detachedLines(detached, where.system, where.ships, w,
          NomadUi.PARA, SPLIT);
      if (two[0].equals(detached)) {
        line(panel, at.line1, detached, NomadUi.warn(), null);
      } else {
        LabelAPI l = line(panel, at.line1, two[0], NomadUi.text(), null);
        l.setHighlight(detached);
        l.setHighlightColor(NomadUi.warn());
      }
      line(panel, at.line2, two[1], NomadUi.text(), null);
      return;
    }

    TickSheet t = view.sheet;
    Rules k = view.rules;
    NeedsLevel level = level(t.needs);
    float school = Residents.schoolGrowth(t);
    float change = NomadPanelFigures.residentsPerMonth(t.residents, t.residentRoom, level, k,
        school);
    boolean leaving = change < -0.05f;
    boolean growing = change > 0.05f;
    String rate = leaving ? NomadUi.pct(k.leavePerMonth(level))
        : growing ? NomadUi.pct(Residents.growthPerYear(k, level, school)) : null;
    String effect = leaving ? NomadStrings.get("nomad_flotilla", "needs_effect_leave", rate)
        : growing ? NomadStrings.get("nomad_flotilla", "needs_effect_grow", rate)
            : NomadStrings.get("nomad_flotilla", "panels_crew_holding");
    if (level.atLeastNormal()) {
      LabelAPI l = line(panel, at.line1, effect, leaving ? NomadUi.bad() : NomadUi.text(), null);
      if (growing) {
        l.setHighlight(rate);
        l.setHighlightColor(NomadUi.good());
      }
      requirementLine(panel, at, t);
      return;
    }
    Color base = leaving ? NomadUi.bad() : NomadUi.warn();
    if (level.atLeastSpartan()) {
      line(panel, at.line1, effect, base, null);
      requirementLine(panel, at, t);
      return;
    }
    String off = NomadStrings.get("nomad_flotilla", "needs_effect_support_off");
    String both = effect + " " + off;
    if (NomadText.fits(both, w, NomadUi.PARA)) {
      line(panel, at.line1, both, base, null);
      requirementLine(panel, at, t);
    } else {
      line(panel, at.line1, effect, base, null);
      line(panel, at.line2, off, NomadUi.warn(), null);
    }
  }

  private static void requirementLine(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      TickSheet t) {
    float change = t.requirement == null ? 0f : t.requirement.change();
    if (NomadHomeFigures.noChange(change)) {
      return;
    }
    String pct = NomadHomeFigures.changePercent(change);
    LabelAPI l = line(panel, at.line2, NomadStrings.get("nomad_flotilla",
        change < 0f ? "needs_req_card_less" : "needs_req_card_more", pct), NomadUi.text(), null);
    l.setHighlight(pct);
    l.setHighlightColor(change < 0f ? NomadUi.good() : NomadUi.bad());
  }

  private static LabelAPI line(CustomPanelAPI panel, NomadGrid.Box box, String text, Color c,
      Alignment align) {
    return label(panel, box.x, box.y, box.w, box.h, NomadText.fit(text, box.w, NomadUi.PARA), c,
        align == null ? Alignment.LMID : align, Face.PARA);
  }

  private static void space(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    TickSheet s = view.standing;
    NomadHomeFigures.SpaceParts parts = NomadHomeFigures.spaceParts(s.space, s.spaceWorks,
        s.spaceStores, s.needs.usedSpace, view.paused);
    BasicNeeds.Reading r = view.sheet.needs;
    boolean isShort = !view.paused && NomadHomeFigures.spaceShort(r);
    Color used = usedColor();
    Color needs = needsColor(view);

    float captionX = 0f;
    if (isShort) {
      NomadMark.add(panel, 0f, at.spaceCaption.y - 1f, NomadHomeFigures.MARK, NomadUi.warn());
      captionX = NomadHomeFigures.MARK_STEP;
    }
    String caption = NomadStrings.get("nomad_flotilla", "panels_space_title");
    label(panel, captionX, at.spaceCaption.y, NomadText.need(caption, NomadUi.PARA),
        at.spaceCaption.h, caption, NomadUi.text(), Alignment.LMID, Face.PARA);
    String total = NomadHomeFigures.whole(parts.total);
    float totalW = NomadText.need(total, NomadUi.PARA);
    label(panel, at.w - totalW, at.spaceCaption.y, totalW, at.spaceCaption.h, total,
        NomadUi.hl(), Alignment.RMID, Face.PARA);

    float[] px = NomadHomeFigures.barParts(at.spaceBar.w, parts.usedShare, parts.inNeedsShare);
    CustomPanelAPI bar = panel.createCustomPanel(at.spaceBar.w, at.spaceBar.h,
        new Bar(px, used, needs));
    panel.addComponent(bar).inTL(at.spaceBar.x, at.spaceBar.y);

    SpaceText x = new SpaceText(view);
    threeLabels(panel, at.spaceParts, at.spaceParts2, at.w, x.left, x.leftN, NomadUi.text(),
        parts.over ? NomadUi.warn() : used, x.centre, x.centreN, needs, x.right, x.rightN,
        isShort ? NomadUi.warn() : NomadUi.text());

    hover(panel, at.space, NomadNeedsTip.space(view));
  }

  private static final class SpaceText {

    final String left;
    final String leftN;
    final String centre;
    final String centreN;
    final String right;
    final String rightN;

    SpaceText(NomadFlotillaView view) {
      TickSheet s = view.standing;
      NomadHomeFigures.SpaceParts parts = NomadHomeFigures.spaceParts(s.space, s.spaceWorks,
          s.spaceStores, s.needs.usedSpace, view.paused);
      BasicNeeds.Reading r = view.sheet.needs;
      boolean isShort = !view.paused && NomadHomeFigures.spaceShort(r);
      leftN = NomadHomeFigures.whole(parts.used);
      left = NomadStrings.get("nomad_flotilla", "ui3_space_used", leftN);
      if (isShort) {
        int[] shown = NomadHomeFigures.hasAndRequires(r.haveSpace, r.nextSpace, r.wantSpace);
        right = NomadStrings.get("nomad_flotilla", "ui3_bar_short",
            NomadHomeFigures.whole(shown[0]), NomadFlotillaView.levelName(r.next),
            NomadHomeFigures.whole(shown[1]));
        rightN = null;
      } else {
        rightN = parts.unused > 0 ? NomadHomeFigures.whole(parts.unused) : null;
        right = rightN == null ? null
            : NomadStrings.get("nomad_flotilla", "top_space_unused", rightN);
      }
      centreN = NomadHomeFigures.whole(parts.inNeeds);
      centre = isShort ? null : NomadStrings.get("nomad_flotilla", "top_space_needs", centreN);
    }

    boolean twoRows(float w) {
      return NomadHomeFigures.partsOnTwoRows(width(left), width(centre), width(right), w);
    }

    private static float width(String text) {
      return text == null ? 0f : NomadText.need(text, NomadUi.PARA);
    }
  }

  static void threeLabels(CustomPanelAPI panel, NomadGrid.Box box, NomadGrid.Box box2, float w,
      String left, String leftN, Color leftText, Color leftC, String centre, String centreN,
      Color centreC, String right, String rightN, Color rightText) {
    boolean twoRows = box2 != null && box2.h > 0f;
    NomadHomeFigures.PartsPlace p = new NomadHomeFigures.PartsPlace(
        left == null ? 0f : NomadText.need(left, NomadUi.PARA),
        centre == null ? 0f : NomadText.need(centre, NomadUi.PARA),
        right == null ? 0f : NomadText.need(right, NomadUi.PARA), w, twoRows);
    if (left != null) {
      LabelAPI l = label(panel, box.x, box.y, p.leftW, box.h,
          NomadText.fit(left, p.leftW, NomadUi.PARA), leftText, Alignment.LMID, Face.PARA);
      if (leftN != null) {
        l.setHighlight(leftN);
        l.setHighlightColor(leftC);
      }
    }
    if (centre != null) {
      LabelAPI l = label(panel, box.x + p.centreX, box.y, p.centreW, box.h,
          NomadText.fit(centre, p.centreW, NomadUi.PARA), NomadUi.text(), Alignment.LMID,
          Face.PARA);
      l.setHighlight(centreN);
      l.setHighlightColor(centreC);
    }
    if (right != null) {
      NomadGrid.Box row = p.rightOnRow2 ? box2 : box;
      LabelAPI l = label(panel, row.x + p.rightX, row.y, p.rightW, row.h,
          NomadText.fit(right, p.rightW, NomadUi.PARA), rightText, Alignment.RMID, Face.PARA);
      if (rightN != null) {
        l.setHighlight(rightN);
        l.setHighlightColor(NomadUi.hl());
      }
    }
  }

  static final class Bar extends BaseCustomUIPanelPlugin {

    private final float[] px;
    private final Color first;
    private final Color second;
    private final Color track = NomadUi.dark();
    private PositionAPI pos;

    Bar(float[] px, Color first, Color second) {
      this.px = px;
      this.first = first;
      this.second = second;
    }

    @Override
    public void positionChanged(PositionAPI position) {
      this.pos = position;
    }

    @Override
    public void render(float alphaMult) {
      if (pos == null) {
        return;
      }
      float x = pos.getX();
      float y = pos.getY();
      float h = pos.getHeight();
      NomadGl.fillRect(x, y, pos.getWidth(), h, track, TRACK_ALPHA, alphaMult);
      if (px[0] > 0f) {
        NomadGl.fillRect(x, y, px[0], h, first, 255, alphaMult);
      }
      if (px[2] > 0f) {
        NomadGl.fillRect(x + px[1], y, px[2], h, second, 255, alphaMult);
      }
    }
  }

  public static NeedsLevel level(BasicNeeds.Reading r) {
    return r == null || r.level == null ? NeedsLevel.NORMAL : r.level;
  }

  public static Color levelColor(NeedsLevel level) {
    if (level == null) {
      return NomadUi.hl();
    }
    if (level.ordinal() < NeedsLevel.SPARTAN.ordinal()) {
      return NomadUi.bad();
    }
    if (level == NeedsLevel.SPARTAN) {
      return NomadUi.warn();
    }
    return level == NeedsLevel.NORMAL ? NomadUi.hl() : NomadUi.good();
  }

  public static Color efficiencyColor(float efficiency) {
    return efficiency >= 0.999f ? NomadUi.good()
        : efficiency <= 0.001f ? NomadUi.bad() : NomadUi.warn();
  }

  public static Color usedColor() {
    return NomadUi.base();
  }

  public static Color needsColor(NomadFlotillaView view) {
    return view.paused ? NomadUi.gray() : levelColor(level(view.sheet.needs));
  }

  private static Color mix(Color a, Color b, float t) {
    return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
        Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
        Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }

  private static void hover(CustomPanelAPI panel, NomadGrid.Box box,
      TooltipMakerAPI.TooltipCreator tip) {
    TooltipMakerAPI el = NomadCell.element(panel, box.w, box.h);
    CustomPanelAPI area = panel.createCustomPanel(box.w, box.h, new BaseCustomUIPanelPlugin());
    el.addCustom(area, 0f);
    el.addTooltipToPrevious(tip, TooltipMakerAPI.TooltipLocation.RIGHT, false);
    NomadCell.place(panel, el, box.x, box.y);
  }
}
