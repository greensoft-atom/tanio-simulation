using System;

namespace UnityEngine.CSSLayout;

internal enum CSSDirection
{
	Inherit = 0,
	LTR = 1,
	RTL = 2,
	[Obsolete("Use LTR instead")]
	LeftToRight = LTR,
	[Obsolete("Use RTL instead")]
	RightToLeft = RTL
}
