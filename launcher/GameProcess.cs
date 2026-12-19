using System.Diagnostics;
using System.Text;
namespace VHaxs.Launcher;

public sealed class GameProcess
{
    Process? _p;
    public event Action<string, bool>? Line;   // text, isStderr
    public event Action<int>? Exited;
    public DateTime Started { get; private set; }
    public bool Running => _p is { HasExited: false };
    public int Pid => _p?.Id ?? 0;
    public int? ExitCode => _p is { HasExited: true } ? _p.ExitCode : null;

    public void Start(string java, IEnumerable<string> args, string workDir)
    {
        var psi = new ProcessStartInfo(java) { WorkingDirectory = workDir, UseShellExecute = false, CreateNoWindow = true,
            RedirectStandardOutput = true, RedirectStandardError = true, StandardOutputEncoding = Encoding.UTF8, StandardErrorEncoding = Encoding.UTF8 };
        foreach (var a in args) psi.ArgumentList.Add(a);
        var p = new Process { StartInfo = psi, EnableRaisingEvents = true };
        p.OutputDataReceived += (_, e) => { if (e.Data != null) Line?.Invoke(e.Data, false); };
        p.ErrorDataReceived += (_, e) => { if (e.Data != null) Line?.Invoke(e.Data, true); };
        p.Exited += (_, _) => { p.WaitForExit(); Exited?.Invoke(p.ExitCode); };
        _p = p; Started = DateTime.Now;
        p.Start(); p.BeginOutputReadLine(); p.BeginErrorReadLine();
    }
    public long MemoryBytes() { try { if (!Running) return 0; _p!.Refresh(); return _p.WorkingSet64; } catch (Exception) { return 0; } }
    public void Stop() { try { if (Running) _p!.Kill(true); } catch (Exception) { } }
}
