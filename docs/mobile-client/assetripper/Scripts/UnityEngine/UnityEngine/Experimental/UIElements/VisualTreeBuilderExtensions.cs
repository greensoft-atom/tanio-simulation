namespace UnityEngine.Experimental.UIElements;

internal static class VisualTreeBuilderExtensions
{
	public static IMBox Box(this VisualTreeBuilder cache, Rect position, GUIContent content, GUIStyle style)
	{
		cache.NextElement<IMBox>(out var widget);
		widget.GenerateControlID();
		widget.position = position;
		widget.text = content.text;
		widget.style = style;
		return widget;
	}

	public static IMButton Button(this VisualTreeBuilder cache, Rect position, GUIContent content, GUIStyle style)
	{
		cache.NextElement<IMButton>(out var widget);
		widget.GenerateControlID();
		widget.position = position;
		widget.text = content.text;
		widget.style = style;
		return widget;
	}

	public static IMButtonGrid ButtonGrid(this VisualTreeBuilder cache, Rect position, int selected, GUIContent[] contents, int xCount, GUIStyle style, GUIStyle firstStyle, GUIStyle midStyle, GUIStyle lastStyle)
	{
		cache.NextElement<IMButtonGrid>(out var widget);
		widget.GenerateControlID();
		widget.position = position;
		widget.contents = contents;
		widget.style = style;
		widget.xCount = xCount;
		widget.selected = selected;
		widget.firstStyle = firstStyle;
		widget.midStyle = midStyle;
		widget.lastStyle = lastStyle;
		return widget;
	}

	public static IMImage DrawTexture(this VisualTreeBuilder cache, Rect position, Texture image, ScaleMode scaleMode, bool alphaBlend, float imageAspect)
	{
		cache.NextElement<IMImage>(out var widget);
		widget.position = position;
		widget.image = image;
		widget.scaleMode = scaleMode;
		widget.alphaBlend = alphaBlend;
		widget.imageAspect = imageAspect;
		return widget;
	}

	public static IMGroup Group(this VisualTreeBuilder cache, Rect position, GUIContent content, GUIStyle style)
	{
		cache.NextView<IMGroup>(out var view);
		view.GenerateControlID();
		view.position = position;
		view.text = content.text;
		view.style = style;
		return view;
	}

	public static IMLabel Label(this VisualTreeBuilder cache, Rect position, GUIContent content, GUIStyle style)
	{
		cache.NextElement<IMLabel>(out var widget);
		widget.position = position;
		widget.text = content.text;
		widget.style = style;
		return widget;
	}

	public static IMTextField PasswordField(this VisualTreeBuilder cache, Rect position, string passwordToShow, string password, char maskChar, int maxLength, GUIStyle style)
	{
		GUIContent content = GUIContent.Temp(passwordToShow);
		if (TouchScreenKeyboard.isSupported)
		{
			return cache.TextField(position, GUIUtility.GetControlID(FocusType.Keyboard), content, multiline: false, maxLength, style, password, maskChar);
		}
		return cache.TextField(position, GUIUtility.GetControlID(FocusType.Keyboard, position), content, multiline: false, maxLength, style, password, maskChar);
	}

	public static IMRepeatButton RepeatButton(this VisualTreeBuilder cache, Rect position, GUIContent content, GUIStyle style, FocusType focusType)
	{
		cache.NextElement<IMRepeatButton>(out var widget);
		widget.GenerateControlID();
		widget.position = position;
		widget.style = style;
		widget.text = content.text;
		widget.focusType = focusType;
		return widget;
	}

	public static IMSlider Slider(this VisualTreeBuilder cache, Rect position, float value, float size, float start, float end, GUIStyle sliderStyle, GUIStyle thumbStyle, bool horiz, int id)
	{
		cache.NextElement<IMSlider>(out var widget);
		if (id != 0)
		{
			widget.AssignControlID(id);
		}
		else
		{
			widget.GenerateControlID();
		}
		widget.SetProperties(position, value, size, start, end, sliderStyle, thumbStyle, horiz);
		return widget;
	}

	public static IMScrollView ScrollView(this VisualTreeBuilder cache, Rect position, Vector2 scrollPosition, Rect viewRect, bool alwaysShowHorizontal, bool alwaysShowVertical, GUIStyle horizontalScrollbar, GUIStyle verticalScrollbar, GUIStyle background)
	{
		cache.NextView<IMScrollView>(out var view);
		view.GenerateControlID();
		view.SetProperties(position, scrollPosition, viewRect, alwaysShowHorizontal, alwaysShowVertical, horizontalScrollbar, verticalScrollbar, background);
		return view;
	}

	public static IMScroller Scroller(this VisualTreeBuilder cache, Rect position, float value, float size, float leftValue, float rightValue, GUIStyle slider, GUIStyle thumb, GUIStyle leftButton, GUIStyle rightButton, bool horiz)
	{
		cache.NextElement<IMScroller>(out var widget);
		widget.GenerateControlID();
		widget.SetProperties(position, value, size, leftValue, rightValue, slider, thumb, leftButton, rightButton, horiz);
		return widget;
	}

	public static IMTextField TextField(this VisualTreeBuilder cache, Rect position, int id, GUIContent content, bool multiline, int maxLength, GUIStyle style, string secureText, char maskChar)
	{
		if (TouchScreenKeyboard.isSupported)
		{
			cache.NextElement<IMTouchScreenTextField>(out var widget);
			if (id != 0)
			{
				widget.AssignControlID(id);
			}
			else
			{
				widget.GenerateControlID();
			}
			widget.position = position;
			widget.text = content.text;
			widget.style = style;
			widget.maxLength = maxLength;
			widget.multiline = multiline;
			widget.secureText = secureText;
			widget.maskChar = maskChar;
			return widget;
		}
		cache.NextElement<IMKeyboardTextField>(out var widget2);
		if (id != 0)
		{
			widget2.AssignControlID(id);
		}
		else
		{
			widget2.GenerateControlID();
		}
		widget2.position = position;
		widget2.text = content.text;
		widget2.style = style;
		widget2.maxLength = maxLength;
		widget2.multiline = multiline;
		return widget2;
	}

	public static IMToggle Toggle(this VisualTreeBuilder cache, Rect position, int id, bool value, GUIContent content, GUIStyle style)
	{
		cache.NextElement<IMToggle>(out var widget);
		if (id != 0)
		{
			widget.AssignControlID(id);
		}
		else
		{
			widget.GenerateControlID();
		}
		widget.position = position;
		widget.text = content.text;
		widget.style = style;
		widget.value = value;
		return widget;
	}
}
