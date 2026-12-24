import React from 'react'

export function Brand() {
  return (
    <div className="brand">
      <svg viewBox="0 0 52 34" aria-hidden="true">
        <path fill="currentColor" d="M12 1H51L47 10H19L17 14H29L25 23H13L9 33H0ZM33 14H45L41 23H29Z" />
      </svg>
      <span>
        FITNESS <em>PROMJENA</em>
      </span>
    </div>
  )
}

export function Equipment() {
  return (
    <svg className="equipment" viewBox="0 0 320 260" aria-hidden="true">
      <defs>
        <linearGradient id="rubber" x2="0" y2="1">
          <stop stopColor="#878c82" />
          <stop offset=".08" stopColor="#42463e" />
          <stop offset=".23" stopColor="#21231f" />
          <stop offset=".58" stopColor="#090b09" />
          <stop offset=".9" stopColor="#101211" />
          <stop offset="1" stopColor="#383c34" />
        </linearGradient>
        <linearGradient id="side" x2=".65" y2="1">
          <stop stopColor="#555954" />
          <stop offset=".5" stopColor="#252925" />
          <stop offset="1" stopColor="#101310" />
        </linearGradient>
        <linearGradient id="metal" x2="0" y2="1">
          <stop stopColor="#2b2e28" />
          <stop offset=".18" stopColor="#f1f1e0" />
          <stop offset=".45" stopColor="#898d83" />
          <stop offset=".54" stopColor="#3d403d" />
          <stop offset=".73" stopColor="#191c1b" />
          <stop offset="1" stopColor="#a1a69e" />
        </linearGradient>
        <linearGradient id="edge" x2=".5" y2="1">
          <stop stopColor="#ebffad" />
          <stop offset=".5" stopColor="#b9ff39" />
          <stop offset="1" stopColor="#4e7911" />
        </linearGradient>
        <pattern id="grip" width="5" height="5" patternUnits="userSpaceOnUse">
          <path d="M0 0L5 5M5 0L0 5" stroke="#080a09" opacity=".65" strokeWidth=".7" />
        </pattern>
        <g id="plate">
          <path d="M0 -65H24A39 65 0 0 1 24 65H0A39 65 0 0 1 0 -65" fill="url(#rubber)" stroke="#111" />
          <ellipse cx="24" rx="39" ry="65" fill="url(#side)" stroke="#70766a" strokeWidth="1.4" />
          <ellipse cx="24" rx="33" ry="56" fill="none" stroke="#141713" strokeWidth="3" />
          <ellipse cx="24" rx="27" ry="46" fill="#111411" stroke="#383d34" strokeWidth="2" />
        </g>
      </defs>
      <g transform="translate(154 131) rotate(-34)">
        <use href="#plate" x="-111" />
        <use href="#plate" x="-86" />
        <ellipse cx="-62" rx="30" ry="51" stroke="url(#edge)" strokeWidth="4" fill="none" />
        <rect x="-63" y="-15" width="148" height="30" fill="url(#metal)" />
        <rect x="-44" y="-15" width="95" height="30" fill="url(#grip)" />
        <use href="#plate" x="65" />
        <use href="#plate" x="90" />
        <ellipse cx="114" rx="30" ry="51" stroke="url(#edge)" strokeWidth="4" fill="none" />
        <ellipse cx="114" rx="21" ry="36" stroke="#4a5046" fill="url(#side)" />
        <text
          x="114"
          y="9"
          fontSize="24"
          fontWeight="900"
          textAnchor="middle"
          fill="#e6eadf"
          transform="translate(40 0) scale(.65 1)"
        >
          FP
        </text>
      </g>
    </svg>
  )
}
