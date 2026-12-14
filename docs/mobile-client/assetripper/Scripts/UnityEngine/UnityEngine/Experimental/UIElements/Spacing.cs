namespace UnityEngine.Experimental.UIElements;

public struct Spacing(float left, float top, float right, float bottom)
{
	public float left = left;

	public float top = top;

	public float right = right;

	public float bottom = bottom;

	public float horizontal => left + right;

	public float vertical => top + bottom;

	public static Rect operator +(Rect r, Spacing a)
	{
		r.x -= a.left;
		r.y -= a.top;
		r.width += a.horizontal;
		r.height += a.vertical;
		return r;
	}

	public static Rect operator -(Rect r, Spacing a)
	{
		r.x += a.left;
		r.y += a.top;
		r.width -= a.horizontal;
		r.height -= a.vertical;
		return r;
	}
}
