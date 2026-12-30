// Schematic, never to scale. Geometry is fixed for readability, while dock
// occupancy, vessel kind and identity always come from the current snapshot.
// Only internal palette and numeric values enter SVG markup. Imported names
// are added separately as plain text by the UI.
const colors = ['#007e83', '#3a77b5', '#c75a39', '#223f60', '#b14835', '#22847a'];
const boxes = ['#ee9855', '#367d98', '#f5c35e', '#e66442', '#32938e', '#eaecec'];
const repeat = (n, render) => Array.from({length:n}, (_, i) => render(i)).join('');
const rect = (x,y,w,h,fill,r=0) =>
  `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${fill}" rx="${r}"/>`;

// A row of corrugated containers, also used for stacks in the freight yard.
function cargo(x, y, n, seed) {
  return repeat(n, i => {
    const left = x + i * 11;
    return rect(left+1,y+2,10,20,'#0c304980') +
      rect(left,y,10,20,boxes[(seed+i*5)%6],1) +
      repeat(3,k => rect(left+2+k*2.5,y+2,1,16,'#ffffff49'));
  });
}

function vessel(ship, index) {
  const hull = colors[index%colors.length];
  const shape = 'M-26 0 H26 Q30 0 30 7 V112 Q28 145 0 161 Q-28 145 -30 112 V7 Q-30 0 -26 0Z';
  const ferry = ship.type === 'Passenger';
  const deck = ferry ?
    rect(-23,8,46,115,'#d6e4e8',12) + rect(-19,13,38,103,'#fff',10) +
    repeat(2,i => rect(-11,26+i*29,22,22,'#c7d9e4',6) + rect(-8,29+i*29,16,16,hull,4) +
      rect(-6,32+i*29,12,9,'#263d51',3)) +
    rect(-11,84,22,23,'#51bdcc',7) +
    repeat(12,i => rect(-26,18+i*8,5,6,'#f4953d',2)+rect(21,18+i*8,5,6,'#f4953d',2)) :
    repeat(4,i => cargo(-21.5,39+i*22,4,index*3+i*2)) +
    rect(-24,32,48,3,'#f9c753') + rect(-23,127,46,3,'#f9c753');
  return `<g transform="translate(118 48) scale(${[1,.95,1.045,.88][index%4]})">
    <path d="${shape}" transform="translate(5 6)" fill="#26586d40"/>
    <path d="${shape}" fill="${hull}" stroke="#173849" stroke-width="2"/>
    <path d="${shape}" transform="translate(0 3) scale(.88 .94)" fill="${ferry?'#fff':'#274457'}" stroke="#ffffffa0" stroke-width="1.5"/>
    ${deck}
    ${rect(-21,6,42,23,'#13314177',3)}${rect(-23,5,46,21,'#f3f5ee',3)}
    ${rect(-15,8,30,13,'#c7d7de',2)}${rect(-9,9,18,8,'#546c7a',2)}
    ${repeat(7,i=>rect(-20+i*6,21,4,3,'#213e54'))}
    <circle cy="139" r="4" fill="#e8f3ee"/><path d="M0 133v14m-6-9h12" stroke="#46606d" stroke-width="2"/>
  </g>`;
}

/** Seamless slices allow ports of any size and horizontal scrolling. */
export function berth(ship, index) {
  return `<svg viewBox="0 0 220 280" preserveAspectRatio="none" aria-hidden="true">
    ${rect(0,0,220,280,'#b3e1e7')}
    ${repeat(5,i=>rect(i*44,0,1,280,'#ffffff42'))}
    ${repeat(7,i=>rect(0,i*44,220,1,'#ffffff42'))}
    ${repeat(46,i=>rect((i*67+index*27)%210,48+(i*i*19+index*12)%230,4+i%6,1.6,'#ffffff73',1))}
    <path d="M0 42H220M64 42V181" stroke="#568b9750" stroke-width="14"/>
    ${rect(0,0,220,41,'#919ea7')}${rect(0,0,220,36,'#d6d7cf')}
    ${rect(0,0,220,12,'#a4aeb2')}
    ${repeat(11,i=>rect(i*20,5,10,1.5,'#eff0e5'))}
    <g transform="translate(${index%2?160:8} 14) scale(.85)">${cargo(0,0,5,index)}</g>
    ${rect(index%2?12:156,17,43,16,'#adb5b8')}${rect(index%2?10:154,15,43,15,'#f3f2ea')}
    ${rect(index%2?10:154,21,43,2,'#c7cdce')}
    ${rect(48,34,30,148,'#778791',2)}${rect(50,32,26,147,'#d5d7d2')}
    ${repeat(8,i=>rect(49,43+i*18,28,1,'#aeb9b9')+rect(75,45+i*18,5,7,'#304758',1))}
    ${repeat(7,i=>rect(60,42+i*20,2,10,'#fff'))}
    ${ship?vessel(ship,index):'<rect x="88" y="57" width="68" height="145" rx="12" stroke="#428593" fill="none" stroke-dasharray="6 6" stroke-width="2"/>'}
    ${repeat(2,i=>`<g transform="translate(49 ${65+76*i})">
      ${rect(3,3,27,19,'#1e384960')}${rect(0,0,26,18,'#ce872c',1)}
      ${rect(0,0,25,15,'#ffc559')}${rect(3,3,8,9,'#525d62')}
      ${rect(13,5,34,6,'#ac691f')}${rect(13,4,34,5,'#ffcf69')}
    </g>`)}
  </svg>`;
}

/** A low-profile side view keeps queue positions distinct from berths. */
export function profile(ship, index) {
  const cargoShip = ship.type === 'Cargo';
  return `<svg width="72" height="40" viewBox="0 0 84 44" aria-hidden="true">
    ${rect(10,15,16,12,'#c6d6df')}${rect(9,11,18,7,'#788e9f')}
    ${rect(15,4,3,7,'#38526a')}
    ${cargoShip?repeat(8,i=>rect(28+(i%4)*11,12+Math.floor(i/4)*7,10,6,boxes[(index+i)%6])):
      repeat(3,i=>rect(19+i*4,19-i*7,54-i*9,7,'#d1dfe5',2)+rect(22+i*4,21-i*7,48-i*9,3,'#416982'))}
    <path fill="${colors[(index+3)%6]}" d="M3 24H66L71 20H82L72 35H12Z"/>
    <path fill="#e77a4a" d="M9 32H74L71 36H12Z"/>
    <path stroke="#8bb9c8" stroke-linecap="round" stroke-width="2" d="M3 37h76M18 41h25m5 0h17"/>
  </svg>`;
}
