import fs from 'node:fs';
import path from 'node:path';

const project = process.cwd();
const source = path.join(project, 'native-assets', 'android', 'res');
const target = path.join(project, 'android', 'app', 'src', 'main', 'res');

if (!fs.existsSync(path.join(project, 'android', 'app', 'src', 'main'))) {
  throw new Error('Android platform is missing. Run `npx cap add android` first.');
}
fs.cpSync(source, target, { recursive: true, force: true });

// Keep Android's system status bar visible and readable over the light BakiBox header.
const stylesFile = path.join(target, 'values', 'styles.xml');
if (fs.existsSync(stylesFile)) {
  let styles = fs.readFileSync(stylesFile, 'utf8');
  styles = styles.replace(/<style\s+name="([^"]+)"([^>]*)>([\s\S]*?)<\/style>/g, (whole, name, attrs, body) => {
    const additions = [];
    const add = (key, value) => {
      if (!body.includes(`name="${key}"`)) additions.push(`        <item name="${key}">${value}</item>`);
    };
    add('android:windowFullscreen', 'false');
    add('android:windowDrawsSystemBarBackgrounds', 'true');
    add('android:statusBarColor', '#F5F6F8');
    add('android:windowLightStatusBar', 'true');
    add('android:navigationBarColor', '#F5F6F8');
    add('android:windowLightNavigationBar', 'true');
    return `<style name="${name}"${attrs}>${body}${additions.length ? `\n${additions.join('\n')}\n    ` : ''}</style>`;
  });
  fs.writeFileSync(stylesFile, styles);
} else {
  console.warn('Android styles.xml not found; no theme edit applied.');
}
console.log('BakiBox Android launcher icons installed; fullscreen remains disabled.');
