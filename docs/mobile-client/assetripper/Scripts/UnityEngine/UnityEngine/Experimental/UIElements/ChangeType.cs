using System;

namespace UnityEngine.Experimental.UIElements;

[Flags]
public enum ChangeType
{
	Layout = 0x10,
	Styles = 8,
	Transform = 4,
	StylesPath = 2,
	Repaint = 1
}
