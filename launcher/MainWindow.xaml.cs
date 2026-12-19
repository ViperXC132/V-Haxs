using System.Collections.ObjectModel;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Threading;
namespace VHaxs.Launcher;

public sealed class LogLine { public string Text { get; init; } = ""; public Brush Brush { get; init; } = Brushes.White; }

public partial class MainWindow : Window
{
    Settings _s = Settings.Load();
    readonly GameProcess _game = new();
    readonly ObservableCollection<LogLine> _log = new();
    readonly ObservableCollection<LogLine> _compat = new();
    readonly DispatcherTimer _timer = new() { Interval = TimeSpan.FromSeconds(1) };
    FrameworkElement[] _pages = Array.Empty<FrameworkElement>();
    static readonly Brush Norm = new SolidColorBrush(Color.FromRgb(0xD8, 0xD8, 0xE0)), WarnB = new SolidColorBrush(Color.FromRgb(0xF2, 0xB1, 0x34)),
        ErrB = new SolidColorBrush(Color.FromRgb(0xFF, 0x4D, 0x6A)), OkB = new SolidColorBrush(Color.FromRgb(0x5C, 0xD6, 0x8A)), Info = new SolidColorBrush(Color.FromRgb(0xDC, 0x14, 0x3C));
    int _lastExit = int.MinValue; string _crash = "No crash detected";

    public MainWindow()
    {
        InitializeComponent();
        _pages = new FrameworkElement[] { pg0, pg1, pg2, pg3, pg4 };
        lstLog.ItemsSource = _log; lstCompat.ItemsSource = _compat;
        _game.Line += (t, err) => Dispatcher.BeginInvoke(() => Append(t, err ? ErrB : null));
        _game.Exited += code => Dispatcher.BeginInvoke(() => OnExited(code));
        _timer.Tick += (_, _) => RefreshMonitor(); _timer.Start();
        LoadSettingsToUi(); RefreshDashboard();
        Closing += (_, _) => { if (_game.Running) _game.Stop(); };
    }

    void Nav(object sender, RoutedEventArgs e) { int i = int.Parse((string)((Button)sender).Tag); for (int k = 0; k < _pages.Length; k++) _pages[k].Visibility = k == i ? Visibility.Visible : Visibility.Collapsed; if (i == 0) RefreshDashboard(); }

    // ---------- console ----------
    void Append(string text, Brush? forced = null, bool launcher = false)
    {
        var b = forced ?? (launcher ? Info : text.Contains("/WARN]") ? WarnB : text.Contains("/ERROR]") || text.Contains("Exception") || text.Contains("FATAL") ? ErrB : Norm);
        if (forced == ErrB && !(text.Contains("/ERROR]") || text.Contains("Exception"))) b = WarnB; // stderr that is not clearly an error shows as warning
        _log.Add(new LogLine { Text = $"[{DateTime.Now:HH:mm:ss}] {text}", Brush = b });
        while (_log.Count > 5000) _log.RemoveAt(0);
        if (chkAuto.IsChecked == true && _log.Count > 0) lstLog.ScrollIntoView(_log[^1]);
    }
    void Own(string t) => Append("[V-HAXS] " + t, null, true);
    void CopyLog_Click(object s, RoutedEventArgs e) { if (_log.Count > 0) Clipboard.SetText(string.Join(Environment.NewLine, _log.Select(l => l.Text))); }
    void ClearLog_Click(object s, RoutedEventArgs e) => _log.Clear();

    // ---------- dashboard ----------
    void RefreshDashboard()
    {
        dInst.Text = string.IsNullOrEmpty(_s.InstanceDir) ? "(none selected - open Instance Manager)" : _s.InstanceDir;
        dMc.Text = "-"; dFabric.Text = "-";
        if (!string.IsNullOrEmpty(_s.VersionId))
            try { var d = CommandBuilder.Describe(_s.GameRoot, _s.VersionId); dMc.Text = d.McVersion; dFabric.Text = d.LoaderVersion != null ? $"Fabric Loader {d.LoaderVersion}" : "Not a Fabric profile"; }
            catch (Exception ex) { dFabric.Text = "Profile error: " + ex.Message; }
        var hax = _s.ResolveHaxJar(); dHax.Text = File.Exists(hax) ? (Scanner.ReadJarVersion(hax) ?? "unknown") : "HAX jar not found";
        dStatus.Text = _game.Running ? "Running" : _lastExit == int.MinValue ? "Not running" : $"Exited ({_lastExit})";
        btnLaunch.IsEnabled = !_game.Running; btnStop.IsEnabled = _game.Running;
    }

    void Launch_Click(object s, RoutedEventArgs e)
    {
        try
        {
            SaveUiToSettings(false);
            var findings = Compat.Run(_s);
            foreach (var f in findings.Where(f => f.Level != "OK")) Own($"{f.Level}: {f.Text}");
            if (findings.Any(f => f.Level == "ERROR")) { Own("Launch aborted: fix the errors above."); Nav(new Button { Tag = "1" }, e); return; }
            var java = Scanner.FindJava(_s)!; var hax = _s.ResolveHaxJar();
            var args = CommandBuilder.Build(_s, hax, out var main);
            Own($"Launching with {java}"); Own($"Main class: {main}; HAX: {hax}");
            _lastExit = int.MinValue; _crash = "No crash detected";
            _game.Start(java, args, _s.InstanceDir);
            Own($"Process started, PID {_game.Pid}"); Nav(new Button { Tag = "1" }, e);
        }
        catch (Exception ex) { Own("Launch failed: " + ex.Message); MessageBox.Show(ex.Message, "V-HAXS launch failed", MessageBoxButton.OK, MessageBoxImage.Error); }
        RefreshDashboard();
    }
    void Stop_Click(object s, RoutedEventArgs e) { Own("Stopping process..."); _game.Stop(); }

    void OnExited(int code)
    {
        _lastExit = code; Own($"Process exited with code {code}");
        string? report = null;
        try { var cr = Path.Combine(_s.InstanceDir, "crash-reports"); if (Directory.Exists(cr)) report = new DirectoryInfo(cr).GetFiles("*.txt").Where(f => f.LastWriteTime >= _game.Started).OrderByDescending(f => f.LastWriteTime).FirstOrDefault()?.FullName; } catch (IOException) { }
        if (report != null) { _crash = "CRASH report: " + report; Append("[V-HAXS] Crash report written: " + report, ErrB); }
        else if (code != 0) { _crash = $"Abnormal exit (code {code}), no crash report found. Check console output."; Append("[V-HAXS] " + _crash, ErrB); }
        else _crash = "Clean exit";
        RefreshDashboard(); RefreshMonitor();
    }

    // ---------- monitor ----------
    void RefreshMonitor()
    {
        mPid.Text = _game.Running ? _game.Pid.ToString() : "-";
        mMem.Text = _game.Running ? $"{_game.MemoryBytes() / 1048576.0:F0} MB" : "-";
        mRun.Text = _game.Running ? $"Running since {_game.Started:HH:mm:ss}" : "Not running";
        mExit.Text = _lastExit == int.MinValue ? "-" : _lastExit.ToString(); mCrash.Text = _crash;
        if (_game.Running != btnStop.IsEnabled) RefreshDashboard();
    }

    // ---------- instances ----------
    void Scan_Click(object s, RoutedEventArgs e)
    {
        lstInst.ItemsSource = Scanner.FindInstances(); SaveUiToSettings(false); lstProf.ItemsSource = Scanner.FindProfiles(_s.GameRoot);
        txtInspect.Text = $"Found {lstInst.Items.Count} instance(s), {lstProf.Items.Count} Fabric profile(s) under {_s.GameRoot}.";
    }
    void BrowseInst_Click(object s, RoutedEventArgs e) { var d = new Microsoft.Win32.OpenFolderDialog(); if (d.ShowDialog() == true) { lstInst.ItemsSource = new[] { new InstanceInfo(d.FolderName, Scanner.ReadMods(d.FolderName).Any(m => m.Id == "vulkanmod")) }; lstInst.SelectedIndex = 0; } }
    void BrowseRoot_Click(object s, RoutedEventArgs e) { var d = new Microsoft.Win32.OpenFolderDialog(); if (d.ShowDialog() == true) { sRoot.Text = d.FolderName; SaveUiToSettings(false); lstProf.ItemsSource = Scanner.FindProfiles(_s.GameRoot); } }
    void Inst_Changed(object s, SelectionChangedEventArgs e)
    {
        if (lstInst.SelectedItem is not InstanceInfo i) return;
        var mods = Scanner.ReadMods(i.Dir);
        txtInspect.Text = $"{i.Dir}\n{mods.Count} mods: " + string.Join(", ", mods.Select(m => $"{m.Id} {m.Version}"));
    }
    void Select_Click(object s, RoutedEventArgs e)
    {
        if (lstInst.SelectedItem is InstanceInfo i) _s.InstanceDir = i.Dir;
        if (lstProf.SelectedItem is string p) _s.VersionId = p;
        _s.Save(); LoadSettingsToUi(); RefreshDashboard(); txtInspect.Text = $"Selected: {_s.InstanceDir} / {(_s.VersionId == "" ? "(no profile)" : _s.VersionId)}";
    }
    void Check_Click(object s, RoutedEventArgs e)
    {
        SaveUiToSettings(false); _compat.Clear();
        foreach (var f in Compat.Run(_s)) _compat.Add(new LogLine { Text = $"[{f.Level}] {f.Text}", Brush = f.Level == "OK" ? OkB : f.Level == "WARN" ? WarnB : ErrB });
    }

    // ---------- settings ----------
    void LoadSettingsToUi() { sJava.Text = _s.JavaPath; sRam.Text = _s.RamMb.ToString(); sRoot.Text = _s.GameRoot; sInst.Text = _s.InstanceDir; sVer.Text = _s.VersionId; sUser.Text = _s.Username; sArgs.Text = _s.ExtraArgs; sHax.Text = _s.HaxJar; }
    bool SaveUiToSettings(bool persist)
    {
        if (!int.TryParse(sRam.Text, out var ram) || ram < 1024 || ram > 65536) { MessageBox.Show("RAM must be a number between 1024 and 65536 MB."); return false; }
        _s.JavaPath = sJava.Text.Trim(); _s.RamMb = ram; _s.GameRoot = sRoot.Text.Trim(); _s.InstanceDir = sInst.Text.Trim(); _s.VersionId = sVer.Text.Trim();
        _s.Username = string.IsNullOrWhiteSpace(sUser.Text) ? "Player" : sUser.Text.Trim(); _s.ExtraArgs = sArgs.Text.Trim(); _s.HaxJar = sHax.Text.Trim();
        if (persist) _s.Save(); return true;
    }
    void SaveSettings_Click(object s, RoutedEventArgs e) { try { if (SaveUiToSettings(true)) { RefreshDashboard(); Own("Settings saved: " + Settings.FilePath); } } catch (Exception ex) { MessageBox.Show(ex.Message); } }
    void ReloadSettings_Click(object s, RoutedEventArgs e) { _s = Settings.Load(); LoadSettingsToUi(); RefreshDashboard(); }
    void OpenCfg_Click(object s, RoutedEventArgs e) { Directory.CreateDirectory(Settings.Dir); Process.Start(new ProcessStartInfo("explorer.exe", Settings.Dir) { UseShellExecute = true }); }
}
