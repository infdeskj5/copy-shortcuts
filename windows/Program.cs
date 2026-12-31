// Copy Shortcuts para Windows.
// Compilado com o csc.exe que acompanha o .NET Framework 4.x (já presente no Windows 10/11),
// por isso o código se limita ao C# 5 (sem interpolação de strings, "?." etc.).
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Runtime.Serialization;
using System.Runtime.Serialization.Json;
using System.Windows.Forms;
using Microsoft.Win32;

[assembly: AssemblyTitle("Copy Shortcuts")]
[assembly: AssemblyProduct("Copy Shortcuts")]
[assembly: AssemblyDescription("Atalhos que copiam textos para a área de transferência")]
[assembly: AssemblyVersion("1.3.0.0")]
[assembly: AssemblyFileVersion("1.3.0.0")]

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
        // "system" (padrão), "light" ou "dark"
        [DataMember(Name = "theme", Order = 3, EmitDefaultValue = false)] public string Theme;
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

    /// <summary>Tema claro/escuro. As cores do escuro são as mesmas do app Android.</summary>
    public static class Theme
    {
        public const string SystemMode = "system", LightMode = "light", DarkMode = "dark";

        public static bool Dark;
        public static Color Back, Surface, Text, TextDim, Input, Border, Hover, Success, Error;

        [DllImport("dwmapi.dll")]
        static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int value, int size);

        [DllImport("uxtheme.dll", CharSet = CharSet.Unicode)]
        static extern int SetWindowTheme(IntPtr hwnd, string appName, string idList);

        public static bool SystemIsDark()
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.OpenSubKey(
                    @"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"))
                {
                    object v = k == null ? null : k.GetValue("AppsUseLightTheme");
                    return v is int && (int)v == 0;
                }
            }
            catch { return false; }
        }

        public static void Resolve(string mode)
        {
            Dark = mode == DarkMode || (mode != LightMode && SystemIsDark());
            if (Dark)
            {
                Back = Color.FromArgb(18, 19, 24);
                Surface = Color.FromArgb(30, 32, 40);
                Text = Color.FromArgb(230, 231, 236);
                TextDim = Color.FromArgb(154, 156, 166);
                Input = Color.FromArgb(37, 39, 48);
                Border = Color.FromArgb(62, 65, 78);
                Hover = Color.FromArgb(48, 51, 62);
                Success = Color.FromArgb(129, 199, 132);
                Error = Color.FromArgb(239, 154, 154);
            }
            else
            {
                Back = Color.FromArgb(245, 246, 250);
                Surface = Color.FromArgb(232, 234, 240);
                Text = Color.FromArgb(27, 28, 32);
                TextDim = Color.FromArgb(105, 108, 118);
                Input = Color.White;
                Border = Color.FromArgb(200, 203, 212);
                Hover = Color.FromArgb(220, 223, 231);
                Success = Color.FromArgb(46, 125, 50);
                Error = Color.Firebrick;
            }
        }

        /// <summary>Barra de título escura/clara. Chamado já em OnHandleCreated, antes de a janela aparecer.</summary>
        public static void TitleBar(IntPtr hwnd)
        {
            int on = Dark ? 1 : 0;
            // 20 = DWMWA_USE_IMMERSIVE_DARK_MODE (Windows 10 20H1+ e 11); 19 nas versões anteriores do 10.
            if (DwmSetWindowAttribute(hwnd, 20, ref on, 4) != 0)
                DwmSetWindowAttribute(hwnd, 19, ref on, 4);
        }

        /// <summary>Barras de rolagem e afins no estilo escuro do Explorer.</summary>
        public static void Scrollbars(Control c)
        {
            if (!c.IsHandleCreated) return;
            try { SetWindowTheme(c.Handle, Dark ? "DarkMode_Explorer" : "Explorer", null); } catch { }
        }

        public static void StyleButton(Button b)
        {
            b.FlatStyle = FlatStyle.Flat;
            b.BackColor = Surface;
            b.ForeColor = Text;
            b.FlatAppearance.BorderColor = Border;
            b.FlatAppearance.BorderSize = 1;
            b.FlatAppearance.MouseOverBackColor = Hover;
            b.FlatAppearance.MouseDownBackColor = Border;
            b.UseVisualStyleBackColor = false;
        }

        public static void StyleMenu(ToolStrip menu)
        {
            menu.Renderer = new ToolStripProfessionalRenderer(new MenuColors());
            menu.BackColor = Surface;
            menu.ForeColor = Text;
        }

        class MenuColors : ProfessionalColorTable
        {
            public MenuColors() { UseSystemColors = false; }
            public override Color ToolStripDropDownBackground { get { return Surface; } }
            public override Color ImageMarginGradientBegin { get { return Surface; } }
            public override Color ImageMarginGradientMiddle { get { return Surface; } }
            public override Color ImageMarginGradientEnd { get { return Surface; } }
            public override Color MenuBorder { get { return Border; } }
            public override Color MenuItemBorder { get { return Hover; } }
            public override Color MenuItemSelected { get { return Hover; } }
            public override Color SeparatorDark { get { return Border; } }
            public override Color SeparatorLight { get { return Surface; } }
            public override Color CheckBackground { get { return Hover; } }
            public override Color CheckSelectedBackground { get { return Border; } }
            public override Color CheckPressedBackground { get { return Border; } }
        }
    }

    /// <summary>
    /// Base das janelas: nunca mostra um quadro branco antes de pintar no tema escuro.
    /// A barra de título é definida antes de a janela aparecer e a janela só fica visível
    /// (Opacity 1) depois de pintada uma vez com as cores do tema.
    /// </summary>
    public class ThemedForm : Form
    {
        public ThemedForm()
        {
            DoubleBuffered = true;
            Opacity = 0;
        }

        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            Theme.TitleBar(Handle);
        }

        protected override void OnShown(EventArgs e)
        {
            base.OnShown(e);
            Update();
            Opacity = 1;
        }
    }

    public class EditorForm : ThemedForm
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
            BackColor = Theme.Back;
            ForeColor = Theme.Text;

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

            foreach (TextBox box in new[] { nameBox, textBox })
            {
                box.Dock = DockStyle.Fill;
                box.BackColor = Theme.Input;
                box.ForeColor = Theme.Text;
                box.BorderStyle = BorderStyle.FixedSingle;
            }
            nameBox.Text = name ?? "";
            textBox.Multiline = true;
            textBox.AcceptsReturn = true;
            textBox.AcceptsTab = true;
            textBox.ScrollBars = ScrollBars.Vertical;
            textBox.Text = text ?? "";
            textBox.HandleCreated += delegate { Theme.Scrollbars(textBox); };

            FlowLayoutPanel buttons = new FlowLayoutPanel();
            buttons.FlowDirection = FlowDirection.RightToLeft;
            buttons.Dock = DockStyle.Fill;
            buttons.AutoSize = true;
            Button cancel = new Button(); cancel.Text = "Cancelar"; cancel.AutoSize = true; cancel.DialogResult = DialogResult.Cancel;
            Button ok = new Button(); ok.Text = "Salvar"; ok.AutoSize = true;
            Theme.StyleButton(cancel);
            Theme.StyleButton(ok);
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

    public class MainForm : ThemedForm
    {
        readonly AppData data;
        readonly Panel bar = new Panel(); // barra inferior: criar atalho, sempre visível, tema
        readonly Button add = new Button();
        readonly Button themeButton = new Button();
        readonly ContextMenuStrip themeMenu = new ContextMenuStrip();
        readonly FlowLayoutPanel tiles = new FlowLayoutPanel();
        readonly Label status = new Label();
        readonly Label empty = new Label();
        readonly ToolTip tip = new ToolTip();
        readonly CheckBox topMost = new CheckBox();
        readonly Timer statusTimer = new Timer();
        readonly List<ContextMenuStrip> tileMenus = new List<ContextMenuStrip>();
        readonly float scale;

        const string Hint = "Clique para copiar  •  Botão direito para editar";

        public MainForm()
        {
            using (Graphics g = CreateGraphics()) scale = g.DpiX / 96f;
            data = Store.Load();
            Theme.Resolve(ThemeMode);

            Text = "Copy Shortcuts";
            Font = new Font("Segoe UI", 10f);
            ClientSize = new Size(S(460), S(420));
            MinimumSize = new Size(S(300), S(220));
            StartPosition = FormStartPosition.CenterScreen;
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

            bar.Dock = DockStyle.Bottom; // fica logo acima da linha de status
            bar.Height = S(48);
            bar.Padding = new Padding(S(10), S(8), S(10), S(8));

            add.Text = "+  Novo atalho";
            add.AutoSize = true;
            add.Dock = DockStyle.Left;
            add.Click += delegate { AddShortcut(); };

            themeButton.Text = "Tema ▾";
            themeButton.AutoSize = true;
            themeButton.Dock = DockStyle.Right;
            themeButton.Click += delegate
            {
                themeMenu.Show(themeButton, new Point(themeButton.Width, 0), ToolStripDropDownDirection.AboveLeft);
            };
            AddThemeItem("Seguir o sistema", Theme.SystemMode);
            AddThemeItem("Claro", Theme.LightMode);
            AddThemeItem("Escuro", Theme.DarkMode);

            Panel gap = new Panel();
            gap.Dock = DockStyle.Right;
            gap.Width = S(12);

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

            bar.Controls.Add(add);
            bar.Controls.Add(topMost);
            bar.Controls.Add(gap);
            bar.Controls.Add(themeButton);

            tiles.Dock = DockStyle.Fill;
            tiles.AutoScroll = true;
            tiles.Padding = new Padding(S(6));
            tiles.FlowDirection = FlowDirection.LeftToRight;
            tiles.WrapContents = true;
            tiles.HandleCreated += delegate { Theme.Scrollbars(tiles); };

            empty.Text = "Nenhum atalho ainda.\nClique em \"+ Novo atalho\" para criar o primeiro.";
            empty.TextAlign = ContentAlignment.MiddleCenter;
            empty.Dock = DockStyle.Fill;

            status.Dock = DockStyle.Bottom;
            status.Height = S(28);
            status.Padding = new Padding(S(10), 0, S(10), 0);
            status.TextAlign = ContentAlignment.MiddleLeft;
            status.Text = Hint;

            statusTimer.Interval = 2500;
            statusTimer.Tick += delegate { statusTimer.Stop(); status.Text = Hint; status.ForeColor = Theme.TextDim; };

            Controls.Add(tiles);
            Controls.Add(empty);
            Controls.Add(bar);
            Controls.Add(status);

            ApplyTheme();
            Rebuild();

            // "Seguir o sistema": acompanha a troca de tema do Windows com o app aberto.
            SystemEvents.UserPreferenceChanged += OnSystemPreferenceChanged;
        }

        string ThemeMode
        {
            get
            {
                string m = data.Theme;
                return m == Theme.LightMode || m == Theme.DarkMode ? m : Theme.SystemMode;
            }
        }

        int S(int px) { return (int)Math.Round(px * scale); }

        void AddThemeItem(string label, string mode)
        {
            ToolStripMenuItem item = new ToolStripMenuItem(label);
            item.Tag = mode;
            item.Click += delegate
            {
                data.Theme = mode == Theme.SystemMode ? null : mode;
                Persist();
                Theme.Resolve(ThemeMode);
                ApplyTheme();
            };
            themeMenu.Items.Add(item);
        }

        void OnSystemPreferenceChanged(object sender, UserPreferenceChangedEventArgs e)
        {
            if (ThemeMode != Theme.SystemMode) return;
            bool wasDark = Theme.Dark;
            Theme.Resolve(ThemeMode);
            if (Theme.Dark != wasDark) ApplyTheme();
        }

        protected override void OnFormClosed(FormClosedEventArgs e)
        {
            SystemEvents.UserPreferenceChanged -= OnSystemPreferenceChanged;
            base.OnFormClosed(e);
        }

        void ApplyTheme()
        {
            SuspendLayout();
            BackColor = Theme.Back;
            ForeColor = Theme.Text;
            bar.BackColor = Theme.Back;
            tiles.BackColor = Theme.Back;
            empty.BackColor = Theme.Back;
            empty.ForeColor = Theme.TextDim;
            status.BackColor = Theme.Surface;
            status.ForeColor = Theme.TextDim;
            topMost.ForeColor = Theme.Text;
            topMost.BackColor = Theme.Back;
            // A caixa nativa fica branca no escuro; a plana usa as cores do tema.
            topMost.FlatStyle = Theme.Dark ? FlatStyle.Flat : FlatStyle.Standard;
            topMost.FlatAppearance.BorderColor = Theme.TextDim;
            topMost.FlatAppearance.CheckedBackColor = Theme.Input;
            topMost.FlatAppearance.MouseOverBackColor = Theme.Hover;
            Theme.StyleButton(add);
            Theme.StyleButton(themeButton);
            Theme.StyleMenu(themeMenu);
            foreach (ContextMenuStrip m in tileMenus) Theme.StyleMenu(m);
            foreach (ToolStripMenuItem item in themeMenu.Items)
                item.Checked = (string)item.Tag == ThemeMode;
            ResumeLayout();

            if (IsHandleCreated)
            {
                Theme.TitleBar(Handle);
                Theme.Scrollbars(tiles);
                // Faz o Windows redesenhar a barra de título já com a nova cor.
                if (Visible) { Opacity = 0.99; Opacity = 1; }
                Invalidate(true);
            }
        }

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
            // Os menus antigos não são descartados aqui: Rebuild pode ser chamado de dentro
            // de um clique no próprio menu (Editar/Excluir).
            tileMenus.Clear();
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
            Theme.StyleMenu(menu);
            tileMenus.Add(menu);
            b.ContextMenuStrip = menu;
            return b;
        }

        void Copy(Shortcut s)
        {
            try
            {
                Clipboard.SetDataObject(s.Text, true, 10, 100);
                ShowStatus("Copiado: " + s.Name, Theme.Success);
            }
            catch (Exception ex)
            {
                ShowStatus("Falha ao copiar: " + ex.Message, Theme.Error);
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
