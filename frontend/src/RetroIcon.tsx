import type { ReactNode } from 'react'

// The shapes use the same saturated colors and angular outlines as the approved icon sheet.
const ink = '#403027'
const paper = '#fff8e8'
const yellow = '#eecb71'
const red = '#a9443a'
const blue = '#9bbbc6'
const green = '#b1c2a1'

const icons: Record<string, ReactNode> = {
  home: <><path d="M8 5h28l4 4v27l-3 4H8l-4-3V9z" fill={yellow}/><path d="M8 5h5v31H8l-4 3V9z" fill={blue}/><path d="M8 36h30l-1 4H8l-4-2z" fill={paper}/><path d="M19 14h14v8H19z" fill={paper}/></>,
  inbox: <><path d="M5 21l5-9h24l5 9v16H5z" fill={green}/><path d="M10 11h24v17H10z" fill={paper}/><path d="m10 11 12 10 12-10" fill="none"/><path d="M5 21h8l3 5h12l3-5h8" fill="none" stroke={yellow} strokeWidth="2"/></>,
  sent: <><path d="M4 10h28v22H4z" fill={paper}/><path d="m4 10 14 11 14-11" fill={yellow}/><path d="m5 31 9-9m17 9-9-9" fill="none"/><path d="M27 21h7v-5l8 7-8 7v-5h-7z" fill={red}/></>,
  write: <><path d="M6 4h23l6 6v29H6z" fill={paper}/><path d="M29 4v6h6" fill={yellow}/><path d="M11 15h16M11 20h14M11 25h9" fill="none" stroke={blue}/><path d="m25 29 12-15 4 4-12 15-6 2z" fill={red}/><path d="m23 35 6-2-4-4z" fill={paper}/></>,
  user: <><path d="M5 5h34v34H5z" fill={blue}/><path d="m17 10-4 4v9l4 4-4 5-5 3-1 4h30l-1-4-6-3-4-5 4-4v-9l-4-4z" fill={paper}/><path d="M8 35h28l1 4H7z" fill={yellow}/></>,
  album: <><path d="M9 5h27l4 4v28l-3 3H9z" fill={red}/><path d="M5 11h7v4H5zm0 10h7v4H5zm0 10h7v4H5z" fill={yellow}/><path d="M16 13h18v18H16z" fill={blue} stroke={paper}/><path d="m17 30 6-7 4 4 3-4 4 5v2z" fill={green} stroke="none"/><circle cx="29" cy="18" r="2" fill={yellow} stroke="none"/></>,
  camera: <><path d="M5 13h8l3-5h12l3 5h8l3 3v20H2V16z" fill={green}/><path d="M5 13h34l3 3v5H2v-5z" fill={paper}/><circle cx="22" cy="26" r="8" fill={paper}/><circle cx="22" cy="26" r="5" fill={blue}/><path d="M33 16h5v3h-5z" fill={yellow}/></>,
  share: <><path d="m17 14 7-7 5-3h5l6 6v6l-9 9-5-5 7-7-2-2-7 7z" fill={blue}/><path d="m27 30-7 7-5 3h-5l-6-6v-6l9-9 5 5-7 7 2 2 7-7z" fill={yellow}/><path d="m16 26 10-10 4 4-10 10z" fill={red}/></>,
}

export function RetroIcon({ name, size = 28 }: { name: string; size?: number }) {
  return <svg className="retro-icon" width={size} height={size} viewBox="0 0 44 44" fill="none" stroke={ink} strokeWidth="1.8" strokeLinejoin="miter" strokeLinecap="square" aria-hidden="true" focusable="false">{icons[name]}</svg>
}
