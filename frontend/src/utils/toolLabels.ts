const TOOL_DISPLAY_NAMES: Record<string, string> = {
  get_league_of_legends_overview: '游戏基础概览',
  get_lol_position_guide: '分路职责指南',
  get_lol_match_phase_guide: '对局阶段指南',
  explain_lol_term: '游戏术语解释',
}

export function getToolDisplayName(name: string): string {
  return TOOL_DISPLAY_NAMES[name] ?? name
}
