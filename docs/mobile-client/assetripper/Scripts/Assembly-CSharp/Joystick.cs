using UnityEngine;
using UnityEngine.EventSystems;

public class Joystick : MonoBehaviour, IDragHandler, IPointerDownHandler, IPointerUpHandler, IEventSystemHandler
{
	public CustomJoystick joystickMovement;

	public CustomJoystick joystickShoot;

	private float halfSize;

	private void Start()
	{
		halfSize = GetComponent<RectTransform>().rect.size.x / 2f;
	}

	public void OnPointerDown(PointerEventData eventData)
	{
		if (!joystickMovement.HasFinger() && !joystickShoot.CheckFingerID(eventData.pointerId) && IsMovementFinger(eventData.position))
		{
			joystickMovement.OnPointerDown(eventData);
		}
		else if (!joystickShoot.HasFinger() && !joystickMovement.CheckFingerID(eventData.pointerId) && !IsMovementFinger(eventData.position))
		{
			joystickShoot.OnPointerDown(eventData);
		}
	}

	public void OnPointerUp(PointerEventData eventData)
	{
		if (joystickMovement.CheckFingerID(eventData.pointerId))
		{
			joystickMovement.OnPointerUp(eventData);
		}
		else if (joystickShoot.CheckFingerID(eventData.pointerId))
		{
			joystickShoot.OnPointerUp(eventData);
		}
	}

	public void OnDrag(PointerEventData eventData)
	{
		if (joystickMovement.CheckFingerID(eventData.pointerId))
		{
			joystickMovement.OnDrag(eventData);
		}
		else if (joystickShoot.CheckFingerID(eventData.pointerId))
		{
			joystickShoot.OnDrag(eventData);
		}
	}

	private bool IsMovementFinger(Vector2 pos)
	{
		return pos.x < halfSize;
	}
}
