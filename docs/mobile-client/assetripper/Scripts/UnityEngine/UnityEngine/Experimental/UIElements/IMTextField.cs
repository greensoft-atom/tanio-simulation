namespace UnityEngine.Experimental.UIElements;

internal abstract class IMTextField : IMElement
{
	public UnityEngine.TextEditor editor { get; protected set; }

	public int maxLength { get; set; }

	public bool multiline { get; set; }

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("IMTextField".GetHashCode(), base.focusType, base.position);
	}

	protected void SyncTextEditor()
	{
		if (maxLength >= 0 && base.text != null && base.text.Length > maxLength)
		{
			base.text = base.text.Substring(0, maxLength);
		}
		editor = (UnityEngine.TextEditor)GUIUtility.GetStateObject(typeof(UnityEngine.TextEditor), base.id);
		editor.text = base.text;
		editor.SaveBackup();
		editor.position = base.position;
		editor.style = base.style;
		editor.multiline = multiline;
		editor.controlID = base.id;
		editor.DetectFocusChange();
	}
}
