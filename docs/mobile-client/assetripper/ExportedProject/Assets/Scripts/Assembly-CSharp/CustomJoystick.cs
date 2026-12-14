using System.Collections;
using UnityEngine;
using UnityEngine.EventSystems;

public class CustomJoystick : MonoBehaviour
{
	public bool ARROW_MODE_ENABLED;

	public RectTransform joystick_trans;

	public RectTransform handlerTrans;

	public bool isDraging;

	private Vector2 pointerPos;

	private float radius;

	private int dragFingerID = -2;

	private Vector3 startPos;

	private Vector2 unityPos = Vector2.zero;

	private void Start()
	{
		radius = joystick_trans.rect.size.x / 2f;
		Init();
		ARROW_MODE_ENABLED = false;
	}

	private void Update()
	{
		if (!ARROW_MODE_ENABLED)
		{
			return;
		}
		unityPos.Set(startPos.x, startPos.y);
		if (Input.GetKey(KeyCode.UpArrow) || Input.GetKey(KeyCode.DownArrow) || Input.GetKey(KeyCode.LeftArrow) || Input.GetKey(KeyCode.RightArrow))
		{
			dragFingerID = -3;
			isDraging = true;
			if (Input.GetKey(KeyCode.UpArrow))
			{
				unityPos += new Vector2(0f, radius);
				handlerTrans.position = CalculateHandlerPosition(startPos, unityPos);
			}
			if (Input.GetKey(KeyCode.DownArrow))
			{
				unityPos -= new Vector2(0f, radius);
				handlerTrans.position = CalculateHandlerPosition(startPos, unityPos);
			}
			if (Input.GetKey(KeyCode.LeftArrow))
			{
				unityPos += new Vector2(0f - radius, 0f);
				handlerTrans.position = CalculateHandlerPosition(startPos, unityPos);
			}
			if (Input.GetKey(KeyCode.RightArrow))
			{
				unityPos += new Vector2(radius, 0f);
				handlerTrans.position = CalculateHandlerPosition(startPos, unityPos);
			}
		}
		else if (isDraging)
		{
			dragFingerID = -2;
			isDraging = false;
			StopCoroutine("JoystickOrigin");
			StartCoroutine("JoystickOrigin");
		}
	}

	public void OnPointerDown(PointerEventData eventData)
	{
		if (dragFingerID == -2)
		{
			dragFingerID = eventData.pointerId;
		}
		if (eventData.pointerId == dragFingerID)
		{
			isDraging = true;
			handlerTrans.position = CalculateHandlerPosition(startPos, eventData.position);
		}
	}

	public void OnPointerUp(PointerEventData eventData)
	{
		if (eventData.pointerId == dragFingerID)
		{
			Reset();
			dragFingerID = -2;
			isDraging = false;
		}
	}

	public void OnDrag(PointerEventData eventData)
	{
		if (eventData.pointerId == dragFingerID)
		{
			isDraging = true;
			handlerTrans.position = CalculateHandlerPosition(startPos, eventData.position);
		}
	}

	public void Init()
	{
		startPos = joystick_trans.position;
		handlerTrans.position = startPos;
	}

	public bool CheckFingerID(int fingerID)
	{
		return fingerID == dragFingerID;
	}

	public bool HasFinger()
	{
		return dragFingerID != -2;
	}

	public float GetInputValue()
	{
		return Mathf.Clamp(Vector3.Magnitude(handlerTrans.position - startPos) / radius, 0f, 1f);
	}

	public Vector2 GetInputDirection()
	{
		return handlerTrans.position - startPos;
	}

	public float GetInputAngles()
	{
		float num = Vector2.Angle(Vector2.up, GetInputDirection());
		if (handlerTrans.position.x < startPos.x)
		{
			num = 360f - num;
		}
		return num;
	}

	public Quaternion GetToRotation()
	{
		return Quaternion.Euler(0f, GetInputAngles() + Camera.main.transform.rotation.eulerAngles.y, 0f);
	}

	private Vector2 CalculateHandlerPosition(Vector2 centerPoint, Vector2 endPoint)
	{
		if (Vector2.Distance(centerPoint, endPoint) > radius)
		{
			Vector2 vector = endPoint - centerPoint;
			vector.Normalize();
			return vector * radius + centerPoint;
		}
		return endPoint;
	}

	public void Reset()
	{
		handlerTrans.position = startPos;
		isDraging = false;
		dragFingerID = -2;
	}

	private IEnumerator JoystickOrigin()
	{
		if (Vector2.Distance(b: handlerTrans.position, a: startPos) > 0f)
		{
			float t = 0f;
			float animDuration = 0.3f;
			while (t < 1f)
			{
				t += Time.deltaTime / animDuration;
				handlerTrans.position = Vector3.Lerp(handlerTrans.position, startPos, t);
				yield return null;
			}
			handlerTrans.position = startPos;
		}
		yield return null;
	}
}
