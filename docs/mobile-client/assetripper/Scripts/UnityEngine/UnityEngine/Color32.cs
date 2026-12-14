using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
[IL2CPPStructAlignment(Align = 4)]
public struct Color32(byte r, byte g, byte b, byte a)
{
	public byte r = r;

	public byte g = g;

	public byte b = b;

	public byte a = a;

	public static implicit operator Color32(Color c)
	{
		return new Color32((byte)(Mathf.Clamp01(c.r) * 255f), (byte)(Mathf.Clamp01(c.g) * 255f), (byte)(Mathf.Clamp01(c.b) * 255f), (byte)(Mathf.Clamp01(c.a) * 255f));
	}

	public static implicit operator Color(Color32 c)
	{
		return new Color((float)(int)c.r / 255f, (float)(int)c.g / 255f, (float)(int)c.b / 255f, (float)(int)c.a / 255f);
	}

	public static Color32 Lerp(Color32 a, Color32 b, float t)
	{
		t = Mathf.Clamp01(t);
		return new Color32((byte)((float)(int)a.r + (float)(b.r - a.r) * t), (byte)((float)(int)a.g + (float)(b.g - a.g) * t), (byte)((float)(int)a.b + (float)(b.b - a.b) * t), (byte)((float)(int)a.a + (float)(b.a - a.a) * t));
	}

	public static Color32 LerpUnclamped(Color32 a, Color32 b, float t)
	{
		return new Color32((byte)((float)(int)a.r + (float)(b.r - a.r) * t), (byte)((float)(int)a.g + (float)(b.g - a.g) * t), (byte)((float)(int)a.b + (float)(b.b - a.b) * t), (byte)((float)(int)a.a + (float)(b.a - a.a) * t));
	}

	public override string ToString()
	{
		return UnityString.Format("RGBA({0}, {1}, {2}, {3})", r, g, b, a);
	}

	public string ToString(string format)
	{
		return UnityString.Format("RGBA({0}, {1}, {2}, {3})", r.ToString(format), g.ToString(format), b.ToString(format), a.ToString(format));
	}
}
