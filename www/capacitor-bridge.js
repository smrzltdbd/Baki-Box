/* BakiBox Capacitor native adapters. Web/PWA keeps using the built-in browser APIs. */
(() => {
  'use strict';
  const cap = window.Capacitor;
  if (!cap?.isNativePlatform?.()) return;

  const register = typeof cap.registerPlugin === 'function'
    ? cap.registerPlugin.bind(cap)
    : null;
  const Preferences = register ? register('Preferences') : cap.Plugins?.Preferences;
  const LocalNotifications = register ? register('LocalNotifications') : cap.Plugins?.LocalNotifications;
  const BackupFiles = register ? register('BakiBoxStorage') : cap.Plugins?.BakiBoxStorage;

  const parsePreference = (value) => {
    if (value == null || value === '') return null;
    try { return JSON.parse(value); } catch { return value; }
  };
  const notificationId = (value) => {
    let hash = 0;
    for (let i = 0; i < String(value).length; i++) hash = (hash * 31 + String(value).charCodeAt(i)) | 0;
    return Math.abs(hash % 2000000000) + 1;
  };
  const isBangla = () => document.documentElement.lang === 'bn';
  const hasRecords = (snapshot) => {
    const data = snapshot?.data || snapshot;
    const any = (profile) => !!profile && ((profile.customers || []).length > 0 || (profile.transactions || []).length > 0 || (profile.reminders || []).length > 0 || (profile.loans || []).length > 0 || (profile.savingsRecords || []).length > 0 || !!profile.settings?.savingsPlan);
    return data?.profiles ? Object.values(data.profiles).some(any) : any(data);
  };

  window.BakiBoxNative = {
    permissions: {
      async check(name) {
        if (name === 'notifications' && LocalNotifications?.checkPermissions) {
          const p = await LocalNotifications.checkPermissions();
          return p?.display || p?.notifications || 'prompt';
        }
        if (name === 'storage') {
          if (!BackupFiles?.isInternalStorageReady) return 'unavailable';
          const result = await BackupFiles.isInternalStorageReady();
          return result?.ok ? 'granted' : 'prompt';
        }
        if (name === 'contacts') return 'ready'; // optional contact picker; manual phone entry remains available
        return 'ready';
      },
      async request(name) {
        if (name === 'notifications' && LocalNotifications?.requestPermissions) {
          const p = await LocalNotifications.requestPermissions();
          return p?.display || p?.notifications || 'prompt';
        }
        if (name === 'storage') {
          if (!BackupFiles?.isInternalStorageReady) return 'unavailable';
          const result = await BackupFiles.isInternalStorageReady();
          return result?.ok ? 'granted' : 'prompt';
        }
        if (name === 'contacts') return 'ready';
        return 'ready';
      }
    },
    storage: {
      async get(key) {
        if (!Preferences?.get) return null;
        const result = await Preferences.get({ key });
        return parsePreference(result?.value);
      },
      async set(key, value) {
        if (!Preferences?.set) return;
        await Preferences.set({ key, value: typeof value === 'string' ? value : JSON.stringify(value) });
      },
      async getRecovery() {
        if (!Preferences?.get) return null;
        const result = await Preferences.get({ key: 'bakibox_recovery_v1' });
        const snapshot = parsePreference(result?.value);
        return snapshot?.data ? snapshot : null;
      },
      async setRecovery(snapshot) {
        if (Preferences?.set) await Preferences.set({ key: 'bakibox_recovery_v1', value: JSON.stringify(snapshot) });
      },
      async hasFolderAccess() { return (await BackupFiles?.hasFolderAccess?.())?.ok === true; },
      async hasPersistentBackupAccess() { return (await BackupFiles?.hasPersistentBackupAccess?.())?.ok === true; },
      async chooseBackupFolder() { return (await BackupFiles?.chooseBackupFolder?.())?.ok === true; },
      async requestPersistentBackup(snapshot) {
        if (!BackupFiles?.createBackupFile) return false;
        const entry = snapshot?.data ? snapshot : { id: 'latest', data: snapshot, createdAt: Date.now(), source: 'persistent backup' };
        const result = await BackupFiles.createBackupFile({ content: JSON.stringify(entry) });
        return result?.persistent === true;
      },
      async findExistingBackup() {
        if (!BackupFiles?.findExistingBackup) return null;
        const result = await BackupFiles.findExistingBackup();
        if (!result?.ok || !result.content) return null;
        try { return JSON.parse(result.content); } catch { return null; }
      },
      async exportRecovery(snapshot) {
        if (!BackupFiles?.exportRecovery) return false;
        await BackupFiles.exportRecovery({ content: JSON.stringify(snapshot) });
        return true;
      },
      async writeRecoveryFile(snapshot) {
        if (!BackupFiles?.writeRecovery) return false;
        const result = await BackupFiles.writeRecovery({ content: JSON.stringify(snapshot), updatePersistent: hasRecords(snapshot) });
        return result?.ok === true;
      },
      async readRecoveryFile() {
        if (!BackupFiles?.readRecovery) return null;
        const result = await BackupFiles.readRecovery();
        if (!result?.ok || !result.content) return null;
        try { return JSON.parse(result.content); } catch { return null; }
      },
      async deleteRecoveryFile() { return (await BackupFiles?.deleteRecovery?.())?.ok === true; },
      async updateWidget(state) { if (BackupFiles?.updateWidget) await BackupFiles.updateWidget(state); },
      async clearPrivateData() {
        for (const key of ['bakibox_data_v1', 'bakibox_recovery_v1']) {
          try { await Preferences?.remove?.({ key }); } catch {}
        }
        try { await BackupFiles?.deleteInternalRecovery?.(); } catch {}
      }
    },
    finance: {
      async scheduleAlarms(scheduleId, alarms) {
        if (BackupFiles?.scheduleLocalAlarms) return BackupFiles.scheduleLocalAlarms({ scheduleId, alarms });
        if (!LocalNotifications?.schedule || !alarms?.length) return { ok: false, exact: false };
        const notifications = alarms.map(item => ({ id: notificationId(`${scheduleId}:${item.id}`), title: item.title, body: item.body, schedule: { at: new Date(item.at) } }));
        await LocalNotifications.schedule({ notifications });
        return { ok: true, exact: false };
      },
      async openCalendarEvent(options) { return BackupFiles?.openCalendarEvent ? BackupFiles.openCalendarEvent(options) : { ok: false }; },
      async openClockAlarm(options) { return BackupFiles?.openClockAlarm ? BackupFiles.openClockAlarm(options) : { ok: false }; },
      async clearAllAlarms() { return BackupFiles?.clearFinanceAlarms ? BackupFiles.clearFinanceAlarms() : { ok: false }; }
    },
    notifications: {
      async checkPermission() {
        if (!LocalNotifications?.checkPermissions) return 'unavailable';
        const p = await LocalNotifications.checkPermissions();
        return p?.display || p?.notifications || 'prompt';
      },
      async requestPermission() {
        if (!LocalNotifications?.requestPermissions) return 'unavailable';
        const p = await LocalNotifications.requestPermissions();
        return p?.display || p?.notifications || 'prompt';
      },
      async scheduleDue(items) {
        if (!LocalNotifications?.schedule || !items?.length) return;
        const notifications = items.map(({ customer, balance }) => {
          const when = new Date(`${customer.dueDate}T09:00:00`);
          if (when.getTime() < Date.now()) when.setTime(Date.now() + 5000);
          return {
            id: notificationId(`due:${customer.id}:${customer.dueDate}`),
            title: isBangla() ? 'BakiBox · পাওনা রিমাইন্ডার' : 'BakiBox · payment reminder',
            body: isBangla()
              ? `${customer.name} · ৳${Number(balance).toLocaleString('bn-BD')} · ${customer.dueDate}`
              : `${customer.name} · ৳${Number(balance).toLocaleString('en-BD')} · due ${customer.dueDate}`,
            schedule: { at: when },
            largeBody: customer.name
          };
        });
        await LocalNotifications.schedule({ notifications });
      }
    },
    messaging: {
      async openWhatsApp({ url }) { window.location.href = url; },
      async openSms({ phone, text }) { window.location.href = `sms:${phone}?body=${encodeURIComponent(text)}`; }
    }
    // Optional future adapter: contacts: { checkPermission, requestPermission, pick }
  };
})();
