const fs = require("fs");
const path = require("path");
const sharp = require("sharp");

const source = fs.readFileSync("app/src/main/java/com/framecanvas/studio/AntIconPaths.java", "utf8");
const output = "app/src/main/res/drawable-nodpi";
fs.mkdirSync(output, { recursive: true });
const cases = /case\s+(\w+):\s+return new String\[\]\{(.*?)\};/gs;
const jobs = [];
let match;
while ((match = cases.exec(source))) {
  const paths = [...match[2].matchAll(/"([^"]+)"/g)].map(value => value[1]);
  const body = paths.map(data => `<path fill="#fff" d="${data}"/>`).join("");
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024" width="96" height="96">${body}</svg>`;
  jobs.push(sharp(Buffer.from(svg)).png().toFile(path.join(output, `studio_icon_${match[1].toLowerCase()}.png`)));
}
Promise.all(jobs).then(() => console.log(`Generated ${jobs.length} icon bitmaps.`));
