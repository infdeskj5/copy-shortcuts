// Copy Shortcuts para Windows.
// Compilado com o csc.exe que acompanha o .NET Framework 4.x (já presente no Windows 10/11),
// por isso o código se limita ao C# 5 (sem interpolação de strings, "?." etc.).
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Runtime.Serialization;
using System.Runtime.Serialization.Json;
using System.Windows.Forms;

[assembly: AssemblyTitle("Copy Shortcuts")]
[assembly: AssemblyProduct("Copy Shortcuts")]
[assembly: AssemblyDescription("Atalhos que copiam textos para a área de transferência")]
[assembly: AssemblyVersion("1.0.0.0")]
[assembly: AssemblyFileVersion("1.0.0.0")]

namespace CopyShortcuts
{
    [DataContract]
    public class Shortcut
    {
        [DataMember(Name = "id", Order = 1)] public string Id;
        [DataMember(Name = "name", Order = 2)] public string Name;
        [DataMember(Name = "text", Order = 3)] public string Text;
    }

    [DataContract]
    public class AppData
    {
        [DataMember(Name = "topMost", Order = 1)] public bool TopMost;
        [DataMember(Name = "shortcuts", Order = 2)] public List<Shortcut> Shortcuts;
    }

    public static class Store
    {
        // Modo portátil: se existir um shortcuts.json ao lado do .exe, ele é usado.
        public static string FilePath
        {
            get
            {
                string portable = Path.Combine(Path.GetDirectoryName(Application.ExecutablePath), "shortcuts.json");
                if (File.Exists(portable)) return portable;
                string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "CopyShortcuts");
                return Path.Combine(dir, "shortcuts.json");
            }
        }

        static DataContractJsonSerializer Serializer()
        {
            return new DataContractJsonSerializer(typeof(AppData));
        }

        public static AppData Load()
        {
            AppData data = null;
            try
            {
                string path = FilePath;
                if (File.Exists(path))
                {
                    // ReadAllText descarta um eventual BOM (ex.: arquivo editado no Bloco de Notas).
                    byte[] json = System.Text.Encoding.UTF8.GetBytes(File.ReadAllText(path));
                    using (MemoryStream ms = new MemoryStream(json))
                        data = (AppData)Serializer().ReadObject(ms);
                }
            }
            catch (Exception ex)
            {
                MessageBox.Show("Não foi possível ler os atalhos salvos:\n" + ex.Message, "Copy Shortcuts",
                    MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
            if (data == null) data = new AppData();
            if (data.Shortcuts == null) data.Shortcuts = new List<Shortcut>();
            return data;
        }

        public static void Save(AppData data)
        {
            string path = FilePath;
            Directory.CreateDirectory(Path.GetDirectoryName(path));
            string tmp = path + ".tmp";
            using (FileStream fs = File.Create(tmp))
                Serializer().WriteObject(fs, data);
            if (File.Exists(path)) File.Replace(tmp, path, null);
            else File.Move(tmp, path);
        }
    }

    public static class Palette
    {
        static readonly Color[] Colors = {
            Color.FromArgb(59, 111, 224), Color.FromArgb(0, 137, 123), Color.FromArgb(142, 68, 173),
            Color.FromArgb(211, 84, 0), Color.FromArgb(46, 125, 50), Color.FromArgb(194, 24, 91),
            Color.FromArgb(69, 90, 100), Color.FromArgb(21, 101, 192)
        };

        // Mesmo algoritmo usado no Android (String.hashCode do Java), para as cores baterem.
        public static Color For(string name)
        {
            int h = 0;
            foreach (char c in name ?? "") h = unchecked(31 * h + c);
            return Colors[(h % Colors.Length + Colors.Length) % Colors.Length];
        }
    }

    public class EditorForm : Form
    {
        readonly TextBox nameBox = new TextBox();
        readonly TextBox textBox = new TextBox();

        public string ShortcutName { get { return nameBox.Text.Trim(); } }
        public string ShortcutText { get { return textBox.Text; } }

        public EditorForm(string title, string name, string text, float scale)
        {
            Text = title;
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.CenterParent;
            Font = new Font("Segoe UI", 10f);
            Padding = new Padding((int)(12 * scale));
            ClientSize = new Size((int)(420 * scale), (int)(300 * scale));

            TableLayoutPanel t = new TableLayoutPanel();
            t.Dock = DockStyle.Fill;
            t.ColumnCount = 1;
            t.RowStyles.Add(new RowStyle(SizeType.AutoSize));
            t.RowStyles.Add(new RowStyle(SizeType.AutoSize));
            t.RowStyles.Add(new RowStyle(SizeType.AutoSize));
            t.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
            t.RowStyles.Add(new RowStyle(SizeType.AutoSize));

            Label l1 = new Label(); l1.Text = "Nome"; l1.AutoSize = true;
            Label l2 = new Label(); l2.Text = "Texto que será copiado"; l2.AutoSize = true;
            l2.Margin = new Padding(3, (int)(8 * scale), 3, 3);

            nameBox.Dock = DockStyle.Fill;
            nameBox.Text = name ?? "";
            textBox.Dock = DockStyle.Fill;
            textBox.Multiline = true;
            textBox.AcceptsReturn = true;
            textBox.AcceptsTab = true;
            textBox.ScrollBars = ScrollBars.Vertical;
            textBox.Text = text ?? "";

            FlowLayoutPanel buttons = new FlowLayoutPanel();
            buttons.FlowDirection = FlowDirection.RightToLeft;
            buttons.Dock = DockStyle.Fill;
            buttons.AutoSize = true;
            Button cancel = new Button(); cancel.Text = "Cancelar"; cancel.AutoSize = true; cancel.DialogResult = DialogResult.Cancel;
            Button ok = new Button(); ok.Text = "Salvar"; ok.AutoSize = true;
            ok.Click += delegate
            {
                if (ShortcutName.Length == 0) { Warn("Dê um nome ao atalho."); nameBox.Focus(); return; }
                if (ShortcutText.Length == 0) { Warn("Digite o texto que será copiado."); textBox.Focus(); return; }
                DialogResult = DialogResult.OK;
            };
            buttons.Controls.Add(cancel);
            buttons.Controls.Add(ok);

            t.Controls.Add(l1, 0, 0);
            t.Controls.Add(nameBox, 0, 1);
            t.Controls.Add(l2, 0, 2);
            t.Controls.Add(textBox, 0, 3);
            t.Controls.Add(buttons, 0, 4);
            Controls.Add(t);

            AcceptButton = ok;
            CancelButton = cancel;
            Shown += delegate { nameBox.Focus(); nameBox.SelectAll(); };
        }

        void Warn(string msg)
        {
            MessageBox.Show(this, msg, Text, MessageBoxButtons.OK, MessageBoxIcon.Information);
        }
    }

    public class MainForm : Form
    {
        readonly AppData data;
        readonly FlowLayoutPanel tiles = new FlowLayoutPanel();
        readonly Label status = new Label();
        readonly Label empty = new Label();
        readonly ToolTip tip = new ToolTip();
        readonly CheckBox topMost = new CheckBox();
        readonly Timer statusTimer = new Timer();
        readonly float scale;

        const string Hint = "Clique para copiar  •  Botão direito para editar";

        public MainForm()
        {
            using (Graphics g = CreateGraphics()) scale = g.DpiX / 96f;
            data = Store.Load();

            Text = "Copy Shortcuts";
            Font = new Font("Segoe UI", 10f);
            ClientSize = new Size(S(460), S(420));
            MinimumSize = new Size(S(260), S(220));
            StartPosition = FormStartPosition.CenterScreen;
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            BackColor = Color.FromArgb(245, 246, 250);

            Panel top = new Panel();
            top.Dock = DockStyle.Top;
            top.Height = S(48);
            top.Padding = new Padding(S(10), S(8), S(10), S(8));

            Button add = new Button();
            add.Text = "+  Novo atalho";
            add.AutoSize = true;
            add.Dock = DockStyle.Left;
            add.FlatStyle = FlatStyle.System;
            add.Click += delegate { AddShortcut(); };

            topMost.Text = "Sempre visível";
            topMost.AutoSize = true;
            topMost.Dock = DockStyle.Right;
            topMost.Checked = data.TopMost;
            TopMost = data.TopMost;
            topMost.CheckedChanged += delegate
            {
                TopMost = topMost.Checked;
                data.TopMost = topMost.Checked;
                Persist();
            };

            top.Controls.Add(add);
            top.Controls.Add(topMost);

            tiles.Dock = DockStyle.Fill;
            tiles.AutoScroll = true;
            tiles.Padding = new Padding(S(6));
            tiles.FlowDirection = FlowDirection.LeftToRight;
            tiles.WrapContents = true;

            empty.Text = "Nenhum atalho ainda.\nClique em \"+ Novo atalho\" para criar o primeiro.";
            empty.TextAlign = ContentAlignment.MiddleCenter;
            empty.Dock = DockStyle.Fill;
            empty.ForeColor = Color.DimGray;

            status.Dock = DockStyle.Bottom;
            status.Height = S(28);
            status.Padding = new Padding(S(10), 0, S(10), 0);
            status.TextAlign = ContentAlignment.MiddleLeft;
            status.ForeColor = Color.DimGray;
            status.BackColor = Color.FromArgb(232, 234, 240);
            status.Text = Hint;

            statusTimer.Interval = 2500;
            statusTimer.Tick += delegate { statusTimer.Stop(); status.Text = Hint; status.ForeColor = Color.DimGray; };

            Controls.Add(tiles);
            Controls.Add(empty);
            Controls.Add(top);
            Controls.Add(status);

            Rebuild();
        }

        int S(int px) { return (int)Math.Round(px * scale); }

        void Persist()
        {
            try { Store.Save(data); }
            catch (Exception ex)
            {
                MessageBox.Show(this, "Não foi possível salvar os atalhos:\n" + ex.Message, Text,
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
            }
        }

        void Rebuild()
        {
            tiles.SuspendLayout();
            foreach (Control c in tiles.Controls) c.Dispose();
            tiles.Controls.Clear();
            foreach (Shortcut s in data.Shortcuts) tiles.Controls.Add(MakeTile(s));
            tiles.ResumeLayout();
            bool none = data.Shortcuts.Count == 0;
            empty.Visible = none;
            tiles.Visible = !none;
        }

        Button MakeTile(Shortcut s)
        {
            Button b = new Button();
            b.Text = s.Name;
            b.Size = new Size(S(132), S(64));
            b.Margin = new Padding(S(5));
            b.FlatStyle = FlatStyle.Flat;
            b.FlatAppearance.BorderSize = 0;
            Color baseColor = Palette.For(s.Name);
            b.BackColor = baseColor;
            b.FlatAppearance.MouseOverBackColor = ControlPaint.Light(baseColor, 0.25f);
            b.FlatAppearance.MouseDownBackColor = ControlPaint.Dark(baseColor, 0.1f);
            b.ForeColor = Color.White;
            b.Font = new Font("Segoe UI Semibold", 10f);
            b.AutoEllipsis = true;
            b.UseMnemonic = false;
            b.Cursor = Cursors.Hand;
            b.Tag = s;
            string preview = s.Text.Length > 300 ? s.Text.Substring(0, 300) + "…" : s.Text;
            tip.SetToolTip(b, preview);
            b.Click += delegate { Copy(s); };

            ContextMenuStrip menu = new ContextMenuStrip();
            menu.Items.Add("Copiar", null, delegate { Copy(s); });
            menu.Items.Add("Editar…", null, delegate { EditShortcut(s); });
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("Mover para trás", null, delegate { MoveShortcut(s, -1); });
            menu.Items.Add("Mover para frente", null, delegate { MoveShortcut(s, +1); });
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("Excluir", null, delegate { Delete(s); });
            b.ContextMenuStrip = menu;
            return b;
        }

        void Copy(Shortcut s)
        {
            try
            {
                Clipboard.SetDataObject(s.Text, true, 10, 100);
                ShowStatus("Copiado: " + s.Name, Color.FromArgb(46, 125, 50));
            }
            catch (Exception ex)
            {
                ShowStatus("Falha ao copiar: " + ex.Message, Color.Firebrick);
            }
        }

        void ShowStatus(string msg, Color color)
        {
            status.Text = msg;
            status.ForeColor = color;
            statusTimer.Stop();
            statusTimer.Start();
        }

        void AddShortcut()
        {
            using (EditorForm f = new EditorForm("Novo atalho", "", "", scale))
            {
                if (f.ShowDialog(this) != DialogResult.OK) return;
                Shortcut s = new Shortcut();
                s.Id = Guid.NewGuid().ToString();
                s.Name = f.ShortcutName;
                s.Text = f.ShortcutText;
                data.Shortcuts.Add(s);
            }
            Persist();
            Rebuild();
        }

        void EditShortcut(Shortcut s)
        {
            using (EditorForm f = new EditorForm("Editar atalho", s.Name, s.Text, scale))
            {
                if (f.ShowDialog(this) != DialogResult.OK) return;
                s.Name = f.ShortcutName;
                s.Text = f.ShortcutText;
            }
            Persist();
            Rebuild();
        }

        void MoveShortcut(Shortcut s, int delta)
        {
            int i = data.Shortcuts.IndexOf(s);
            int j = i + delta;
            if (i < 0 || j < 0 || j >= data.Shortcuts.Count) return;
            data.Shortcuts[i] = data.Shortcuts[j];
            data.Shortcuts[j] = s;
            Persist();
            Rebuild();
        }

        void Delete(Shortcut s)
        {
            if (MessageBox.Show(this, "Excluir o atalho \"" + s.Name + "\"?", Text,
                    MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes) return;
            data.Shortcuts.Remove(s);
            Persist();
            Rebuild();
        }
    }

    static class Program
    {
        [STAThread]
        static void Main()
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new MainForm());
        }
    }
}
